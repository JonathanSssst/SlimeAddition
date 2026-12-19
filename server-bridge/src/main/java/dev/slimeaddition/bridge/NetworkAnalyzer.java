package dev.slimeaddition.bridge;

import static dev.slimeaddition.protocol.AnalyzerWire.*;

import com.balugaq.netex.api.events.NetworkRootReadyEvent;
import com.xzavier0722.mc.plugin.slimefun4.storage.controller.SlimefunBlockData;
import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;

import io.github.sefiraat.networks.slimefun.network.NetworkController;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.libraries.dough.protection.Interaction;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.*;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * All subscription and Bukkit operations run on the server thread. No client-supplied positions.
 */
final class NetworkAnalyzer implements Listener, PluginMessageListener {
    private final SlimeAdditionBridge plugin;
    private final boolean debug;
    private final Map<UUID, Integer> compatible = new HashMap<>();
    private final Map<UUID, Session> viewers = new HashMap<>();
    private final Map<UUID, Long> clicks = new HashMap<>();
    private final Map<Location, Watch> watches = new ConcurrentHashMap<>();
    private long nextSession;
    private boolean running = true;

    private record Ready(long created, int identity, long joules) {}

    private static final class Watch {
        volatile Ready ready;
        long nextSample;
        NetworkTopology topology;
        long topologyRevision;
    }

    private static final class Session {
        final long id;
        final Location location;
        final UUID world;
        final SlimefunBlockData controller;
        final long started = System.nanoTime();
        long lastAlive = started;
        long sequence;
        long topologyRevision;
        boolean opened;

        Session(long id, Location location, SlimefunBlockData controller) {
            this.id = id;
            this.location = location;
            this.world = location.getWorld().getUID();
            this.controller = controller;
        }
    }

    private NetworkAnalyzer(SlimeAdditionBridge plugin) {
        this.plugin = plugin;
        debug = plugin.getConfig().getBoolean("debug");
    }

    static Runnable start(SlimeAdditionBridge plugin) {
        var service = new NetworkAnalyzer(plugin);
        var messenger = Bukkit.getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, CHANNEL);
        messenger.registerIncomingPluginChannel(plugin, CHANNEL, service);
        Bukkit.getPluginManager().registerEvents(service, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, service::tick, 1, 2);
        plugin.getLogger().info("Read-only Networks analyzer v" + VERSION + " enabled.");
        return service::stop;
    }

    private void stop() {
        running = false;
        for (UUID id : List.copyOf(viewers.keySet())) remove(id, "分析桥接已停用");
        compatible.clear();
        clicks.clear();
        watches.clear();
    }

    @EventHandler
    public void disabled(PluginDisableEvent e) {
        if (e.getPlugin().getName().equals("Networks")) stop();
    }

    // The controller publishes a new root to its ConcurrentHashMap before this async callback.
    // Publish only scalars. Never enqueue a root, its children, a menu or an ItemStack.
    @EventHandler(priority = EventPriority.MONITOR)
    public void ready(NetworkRootReadyEvent event) {
        if (watches.isEmpty()) return;
        var root = event.getRoot();
        var watch = watches.get(root.getController());
        if (watch != null)
            watch.ready =
                    new Ready(
                            root.getCREATED_TIME(),
                            System.identityHashCode(root),
                            root.getRootPower());
    }

    @EventHandler
    public void quit(PlayerQuitEvent e) {
        forget(e.getPlayer());
    }

    @EventHandler
    public void change(PlayerChangedWorldEvent e) {
        remove(e.getPlayer().getUniqueId(), "已切换世界");
    }

    @EventHandler
    public void unregister(PlayerUnregisterChannelEvent e) {
        if (e.getChannel().equals(CHANNEL)) forget(e.getPlayer());
    }

    private void forget(Player player) {
        compatible.remove(player.getUniqueId());
        clicks.remove(player.getUniqueId());
        remove(player.getUniqueId(), null);
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] bytes) {
        if (!running || !CHANNEL.equals(channel) || bytes.length > 12 || !Bukkit.isPrimaryThread())
            return;
        UUID id = player.getUniqueId();
        try {
            var msg = decode(bytes);
            if (msg instanceof Hello h) {
                if (h.version() != VERSION || (h.capabilities() & READ) == 0) {
                    forget(player);
                    return;
                }
                int caps = h.capabilities() & (READ | LINES | TOPOLOGY);
                if (compatible.putIfAbsent(id, caps) == null)
                    send(player, new Hello(VERSION, caps));
            } else {
                var session = viewers.get(id);
                if (session == null) return;
                if (msg instanceof Close c && c.session() == session.id) remove(id, null);
                if (msg instanceof Alive a && a.session() == session.id)
                    session.lastAlive = System.nanoTime();
            }
        } catch (IOException ignored) {
            /* Reject malformed control packets without amplifying traffic. */
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void interact(PlayerInteractEvent event) {
        Player p = event.getPlayer();
        UUID id = p.getUniqueId();
        if (!running
                || event.getAction() != Action.RIGHT_CLICK_BLOCK
                || event.getHand() != EquipmentSlot.HAND
                || event.useInteractedBlock() == Event.Result.DENY
                || p.isSneaking()
                || !compatible.containsKey(id)
                || !p.getInventory().getItemInMainHand().getType().isAir()
                || event.getClickedBlock() == null) return;
        Location l = event.getClickedBlock().getLocation();
        var data = StorageCacheUtils.getBlock(l);
        if (data == null || !(SlimefunItem.getById(data.getSfId()) instanceof NetworkController))
            return;
        Long last = clicks.get(id);
        if (last != null && age(last) < 400) return;
        clicks.put(id, System.nanoTime());
        remove(id, "已切换网络");
        Session session = new Session(++nextSession, l, data);
        String issue;
        try {
            issue = invalid(p, session);
        } catch (RuntimeException | LinkageError unavailable) {
            issue = "无法核实控制器权限";
        }
        if (issue != null) {
            p.sendMessage("网络分析仪 · " + issue);
            return;
        }
        viewers.put(id, session);
        watches.computeIfAbsent(l, k -> new Watch());
        if (debug) plugin.getLogger().info("Analyzer pending subscribers=" + viewers.size());
    }

    private static long age(long since) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - since);
    }

    static boolean allowed(Player p, Location location, SlimefunItem sf) {
        if (sf == null
                || !sf.canUse(p, false)
                || !Slimefun.getProtectionManager()
                        .hasPermission(p, location, Interaction.INTERACT_BLOCK)) return false;
        var menu = StorageCacheUtils.getMenu(location);
        return menu == null || menu.getPreset().canOpen(location.getBlock(), p);
    }

    private String invalid(Player p, Session s) {
        var l = s.location;
        if (p == null
                || !p.isOnline()
                || p.isDead()
                || !s.world.equals(p.getWorld().getUID())
                || l.clone().add(.5, .5, .5).distanceSquared(p.getLocation()) > 64)
            return "已离开控制器范围";
        if (!l.isChunkLoaded()
                || StorageCacheUtils.getBlock(l) != s.controller
                || s.controller.isPendingRemove()
                || !s.controller.isDataLoaded()
                || !(SlimefunItem.getById(s.controller.getSfId()) instanceof NetworkController sf)
                || l.getBlock().getType() != sf.getItem().getType()) return "控制器已拆除、更换或卸载";
        if (!p.hasPermission("slimeaddition.bridge.analyze")
                || p.getGameMode() == GameMode.SPECTATOR
                || !allowed(p, l, sf)) return "无权访问控制器";
        if (age(s.lastAlive) > 10000) return "分析连接超时";
        return null;
    }

    private void remove(UUID id, String reason) {
        var s = viewers.remove(id);
        if (s == null) return;
        if (viewers.values().stream().noneMatch(v -> v.location.equals(s.location)))
            watches.remove(s.location);
        Player p = Bukkit.getPlayer(id);
        if (reason != null && p != null && p.isOnline()) {
            if (!s.opened) p.sendMessage("网络分析仪 · " + reason);
            else send(p, new Close(s.id, reason));
        }
        if (debug)
            plugin.getLogger()
                    .info("Analyzer subscribers=" + viewers.size() + " watches=" + watches.size());
    }

    private void tick() {
        if (!running || viewers.isEmpty()) return;
        Map<Location, List<Player>> groups = new HashMap<>();
        for (UUID id : List.copyOf(viewers.keySet())) {
            Session s = viewers.get(id);
            Player p = Bukkit.getPlayer(id);
            try {
                String issue = invalid(p, s);
                if (issue != null) {
                    remove(id, issue);
                    continue;
                }
                groups.computeIfAbsent(s.location, k -> new ArrayList<>()).add(p);
            } catch (RuntimeException | LinkageError ex) {
                remove(id, "无法核实访问权限");
            }
        }
        groups.forEach(
                (l, players) -> {
                    try {
                        sample(l, players);
                    } catch (NetworkSample.Unavailable unavailable) {
                        for (var p : players) remove(p.getUniqueId(), unavailable.getMessage());
                    } catch (RuntimeException | LinkageError ex) {
                        for (var p : players) remove(p.getUniqueId(), "读取失败，请核对 Networks 构建或保护插件");
                        plugin.getLogger()
                                .warning(
                                        "Analyzer stopped a sample: "
                                                + ex.getClass().getSimpleName());
                    }
                });
    }

    private void sample(Location l, List<Player> players) {
        var watch = watches.get(l);
        if (watch == null) return;
        var ready = watch.ready;
        long start = System.nanoTime();
        if (start < watch.nextSample) return;
        var root = NetworkController.getNetworks().get(l);
        if (ready == null
                || root == null
                || ready.created != root.getCREATED_TIME()
                || ready.identity != System.identityHashCode(root)
                || System.currentTimeMillis() - ready.created > 3000) {
            for (var p : players) {
                var s = viewers.get(p.getUniqueId());
                if (s.sequence > 0 || age(s.started) > 3500)
                    remove(p.getUniqueId(), "网络根未就绪或已过期，请稍后再试");
            }
            return;
        }
        var scope = NetworkSample.inspect(root);
        players.removeIf(
                p -> {
                    if (scope.authorized(p)) return false;
                    remove(p.getUniqueId(), "无法确认关联设备或库存的访问权限");
                    return true;
                });
        if (players.isEmpty()) return;
        int bytes = 0;
        for (var p : players) {
            var s = viewers.get(p.getUniqueId());
            if (!s.opened) {
                bytes +=
                        send(
                                p,
                                new Open(
                                        s.id,
                                        l.getWorld().getName(),
                                        l.getBlockX(),
                                        l.getBlockY(),
                                        l.getBlockZ()));
                s.opened = true;
            }
        }
        var data = scope.read(root);
        var ports =
                data.issue().isEmpty() && players.stream().anyMatch(this::wantsLines)
                        ? ProductionLine.read(scope)
                        : List.<ProductionLine.Port>of();
        if (root != NetworkController.getNetworks().get(l)) return;
        if (players.stream().anyMatch(p -> capable(p, TOPOLOGY))) {
            var topology = NetworkTopology.read(root, scope);
            if (!topology.equals(watch.topology)) {
                watch.topology = topology;
                watch.topologyRevision++;
            }
        }
        watch.nextSample = start + 2_000_000_000L;
        for (var p : players) {
            var s = viewers.get(p.getUniqueId());
            if (s == null) continue;
            if (s.sequence == 0 && debug)
                plugin.getLogger().info("Analyzer firstMs=" + age(s.started));
            long seq = ++s.sequence;
            var rows = data.rows();
            bytes +=
                    send(
                            p,
                            new Header(
                                    s.id,
                                    seq,
                                    ready.created,
                                    root.getNodeCount(),
                                    root.getMaxNodes(),
                                    root.isOverburdened(),
                                    ready.joules,
                                    scope.types(),
                                    data.issue(),
                                    data.flow(),
                                    rows.size()));
            for (int i = 0; i < rows.size(); i += PAGE_SIZE)
                bytes +=
                        send(
                                p,
                                new Page(
                                        s.id,
                                        seq,
                                        i,
                                        rows.subList(i, Math.min(i + PAGE_SIZE, rows.size()))));
            if (wantsLines(p) && data.issue().isEmpty()) {
                var routes = ProductionLine.visible(ports, p);
                // An explicit empty page distinguishes an empty network from a dropped update.
                int total = routes.size();
                for (int i = 0; i < Math.max(1, total); i += PAGE_SIZE)
                    bytes +=
                            send(
                                    p,
                                    new Routes(
                                            s.id,
                                            seq,
                                            i,
                                            total,
                                            routes.subList(i, Math.min(i + PAGE_SIZE, total))));
            }
            if (capable(p, TOPOLOGY)) bytes += sendTopology(p, s, watch, seq);
            bytes += send(p, new End(s.id, seq));
        }
        if (debug)
            plugin.getLogger()
                    .info(
                            "Analyzer viewers="
                                    + players.size()
                                    + " rows="
                                    + data.rows().size()
                                    + " bytes="
                                    + bytes
                                    + " sampleUs="
                                    + (System.nanoTime() - start) / 1000);
    }

    private boolean wantsLines(Player player) {
        return capable(player, LINES);
    }

    private boolean capable(Player player, int capability) {
        return (compatible.getOrDefault(player.getUniqueId(), 0) & capability) != 0;
    }

    private int sendTopology(Player p, Session session, Watch watch, long sequence) {
        var topology = watch.topology;
        var devices = topology.devices();
        int bytes =
                send(
                        p,
                        new Topology(
                                session.id,
                                sequence,
                                watch.topologyRevision,
                                devices.size(),
                                topology.issue()));
        // The channel is ordered. Refresh occasionally to recover from an incomplete client sample.
        if (session.topologyRevision != watch.topologyRevision || sequence % 15 == 0) {
            for (int i = 0; i < devices.size(); i += PAGE_SIZE)
                bytes +=
                        send(
                                p,
                                new Devices(
                                        session.id,
                                        sequence,
                                        i,
                                        devices.subList(
                                                i, Math.min(i + PAGE_SIZE, devices.size()))));
            session.topologyRevision = watch.topologyRevision;
        }
        return bytes;
    }

    private int send(Player p, Message msg) {
        try {
            byte[] bytes = encode(msg);
            p.sendPluginMessage(plugin, CHANNEL, bytes);
            return bytes.length;
        } catch (IOException ex) {
            throw new IllegalArgumentException(ex);
        }
    }
}

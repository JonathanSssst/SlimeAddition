package dev.slimeaddition.bridge;

import static dev.slimeaddition.protocol.AnalyzerWire.*;

import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;

import io.github.sefiraat.networks.slimefun.network.NetworkDirectional;
import io.github.sefiraat.networks.slimefun.network.NetworkExport;
import io.github.sefiraat.networks.slimefun.network.NetworkGrabber;
import io.github.sefiraat.networks.slimefun.network.NetworkImport;
import io.github.sefiraat.networks.slimefun.network.pusher.AbstractNetworkPusher;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;

import me.mrCookieSlime.Slimefun.Objects.SlimefunItem.abstractItems.AContainer;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;
import me.mrCookieSlime.Slimefun.api.item_transport.ItemTransportFlow;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;

import java.util.*;

/**
 * One main-thread sample of configuration. No reads from mutable transfer logs or output stacks.
 */
final class ProductionLine {
    private static final String SINGULARITY_CONSTRUCTOR_CLASS =
            "io.github.mooy1.infinityexpansion.items.machines.SingularityConstructor";

    private ProductionLine() {}

    record Port(Location at, Location target, Role role, String name, List<String> details) {
        Route issue(String reason) {
            return route(Role.ISSUE, name + position(at), reason);
        }

        Route route(Role role, String device, String detail) {
            return new Route(role, at.getBlockX(), at.getBlockY(), at.getBlockZ(), device, detail);
        }
    }

    static List<Port> read(NetworkSample sample) {
        var ports = new ArrayList<Port>();
        for (var at : sample.ports()) {
            var item = sample.devices().get(at);
            try {
                ports.add(readPort(at, item));
            } catch (RuntimeException | LinkageError unavailable) {
                ports.add(problem(at, "物流接口", "接口配置读取失败"));
            }
        }
        return ports;
    }

    private static Port problem(Location at, String name, String reason) {
        return new Port(at, null, Role.ISSUE, name, List.of(reason));
    }

    private static Port readPort(Location at, SlimefunItem item) {
        String name = label(item);
        if (!at.isChunkLoaded()) return problem(at, name, "接口区块未加载");
        var data = StorageCacheUtils.getBlock(at);
        if (data == null
                || data.isPendingRemove()
                || !data.isDataLoaded()
                || !data.getSfId().equals(item.getId())
                || data.getBlockMenu() == null) return problem(at, name, "接口菜单未就绪");
        if (item instanceof NetworkImport)
            return new Port(at, null, Role.IMPORT, name, List.of("输入槽"));
        if (item instanceof NetworkExport)
            return templates(at, null, Role.EXPORT, name, data.getBlockMenu(), new int[] {20});
        // Vanilla and point-to-point variants may share a NodeType, but use different rules.
        if (!(item instanceof AbstractNetworkPusher) && !(item instanceof NetworkGrabber))
            return problem(at, name, "暂不支持该接口");
        // setDirection persists the selected face here. Avoid the plugin's mutable HashMap cache.
        var face = data.getData(NetworkDirectional.DIRECTION);
        if (face == null || face.equals("SELF")) return problem(at, name, "方向未设置");
        var direction = BlockFace.valueOf(face);
        if (!NetworkDirectional.VALID_FACES.contains(direction)) return problem(at, name, "方向无效");
        Location target = at.clone().add(direction.getDirection());
        if (item instanceof AbstractNetworkPusher pusher)
            return templates(
                    at, target, Role.FEED, name, data.getBlockMenu(), pusher.getItemSlots());
        return new Port(at, target, Role.RETURN, name, List.of("输出槽"));
    }

    private static Port templates(
            Location at, Location target, Role role, String name, BlockMenu menu, int[] slots) {
        var entries = new LinkedHashSet<String>();
        for (var slot : slots) {
            var stack = menu.getItemInSlot(slot);
            if (stack == null || stack.getType().isAir()) continue;
            var sf = SlimefunItem.getByItem(stack);
            if (sf != null) entries.add(label(sf) + " · " + shorten(sf.getId(), 28));
            else if (!stack.hasItemMeta()) entries.add(stack.getType().getKey().toString());
            else entries.add("自定义模板 · 身份待核实");
        }
        if (entries.isEmpty()) return problem(at, name, "未放入模板");
        return new Port(at, target, role, name, List.copyOf(entries));
    }

    private static String label(SlimefunItem sf) {
        String label = ChatColor.stripColor(Objects.toString(sf.getItemName(), "")).strip();
        return shorten(label.isEmpty() ? sf.getId() : label, 30);
    }

    private static String shorten(String s, int max) {
        String clean = s.replaceAll("\\p{Cntrl}", " ");
        return clean.length() <= max ? clean : clean.substring(0, max - 1) + "…";
    }

    private static String position(Location l) {
        return " (" + l.getBlockX() + ", " + l.getBlockY() + ", " + l.getBlockZ() + ")";
    }

    static List<Route> visible(List<Port> ports, Player player) {
        var routes = new ArrayList<Route>();
        for (var port : ports) {
            try {
                append(routes, port, player);
            } catch (RuntimeException | LinkageError unavailable) {
                routes.add(port.issue("无法核实机器或权限"));
            }
            if (routes.size() > MAX_ROWS)
                return List.of(port.issue("产线超过 " + MAX_ROWS + " 条，无法完整显示"));
        }
        routes.sort(
                Comparator.comparingInt(
                                (Route r) ->
                                        switch (r.role()) {
                                            case FEED, RETURN -> 0;
                                            case IMPORT, EXPORT -> 1;
                                            case ISSUE -> 2;
                                        })
                        .thenComparing(Route::device)
                        .thenComparing(Route::role)
                        .thenComparingInt(Route::x)
                        .thenComparingInt(Route::y)
                        .thenComparingInt(Route::z));
        return routes;
    }

    private static void append(List<Route> routes, Port port, Player player) {
        var target = port.target();
        String device = port.name() + position(port.at());
        if (target != null) {
            if (!target.isChunkLoaded()) {
                routes.add(port.issue("相邻区块未加载"));
                return;
            }
            var data = StorageCacheUtils.getBlock(target);
            if (data == null
                    || data.isPendingRemove()
                    || !data.isDataLoaded()
                    || data.getBlockMenu() == null) {
                routes.add(port.issue("相邻机器未就绪"));
                return;
            }
            var item = SlimefunItem.getById(data.getSfId());
            if (!NetworkAnalyzer.allowed(player, target, item)) {
                routes.add(port.issue("无法确认机器访问权"));
                return;
            }
            boolean feed = port.role() == Role.FEED;
            int[] slots = machineSlots(item, data.getBlockMenu(), feed);
            if (slots == null) {
                routes.add(port.issue("未识别机器输入输出槽"));
                return;
            }
            if (slots.length == 0) {
                routes.add(port.issue(feed ? "机器没有输入槽" : "机器没有输出槽"));
                return;
            }
            device = label(item) + position(target);
        }
        for (String detail : port.details()) routes.add(port.route(port.role(), device, detail));
    }

    private static int[] machineSlots(SlimefunItem item, BlockMenu menu, boolean feed) {
        if (item instanceof AContainer machine)
            return feed ? machine.getInputSlots() : machine.getOutputSlots();
        if (item.getClass().getName().equals(SINGULARITY_CONSTRUCTOR_CLASS)
                && (item.getId().equals("SINGULARITY_CONSTRUCTOR")
                        || item.getId().equals("SINGULARITY_CONSTRUCTOR_2"))) {
            // This preset's menu-aware overload returns the constructor's fixed slots.
            var flow = feed ? ItemTransportFlow.INSERT : ItemTransportFlow.WITHDRAW;
            return menu.getPreset().getSlotsAccessedByItemTransport(menu, flow, null);
        }
        return null;
    }
}

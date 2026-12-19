package lab;

import com.balugaq.netex.api.data.StorageUnitData;
import com.balugaq.netex.api.enums.StorageUnitType;
import com.balugaq.netex.api.events.NetworkRootReadyEvent;
import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;
import com.ytdd9527.networksexpansion.implementation.machines.unit.NetworksDrawer;
import com.ytdd9527.networksexpansion.utils.databases.DataStorage;

import io.github.sefiraat.networks.network.NetworkRoot;
import io.github.sefiraat.networks.slimefun.network.*;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;

import org.bukkit.*;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Disposable world only. This fixture writes blocks and inventory, unlike the read-only bridge. */
public final class Fixture extends JavaPlugin implements Listener {
    private World world;
    private final AtomicInteger roots = new AtomicInteger();
    private boolean built;
    private int limitClicks;

    private Location at(int x, int z) {
        return new Location(world, x, 65, z);
    }

    @Override
    public void onEnable() {
        if (!"127.0.0.1".equals(getServer().getIp()) || !Boolean.getBoolean("sa.disposable"))
            throw new IllegalStateException("Requires disposable loopback world");
        world = Bukkit.getWorlds().getFirst();
        getServer().getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler()
                .runTaskLater(
                        this,
                        () -> {
                            for (int x = 1; x <= 14; x++)
                                for (int z = 1; z <= 14; z++)
                                    at(x, z).clone()
                                            .subtract(0, 1, 0)
                                            .getBlock()
                                            .setType(Material.STONE);
                            world.setSpawnLocation(8, 65, 10);
                            world.setTime(1000);
                            world.setStorm(false);
                            getLogger().info("READY");
                        },
                        50);
    }

    private void put(int x, int z, String name) {
        put(at(x, z), name);
    }

    private void put(Location l, String name) {
        var sf = Objects.requireNonNull(SlimefunItem.getById("NTW_" + name), name);
        l.getBlock().setType(sf.getItem().getType(), false);
        var data =
                Slimefun.getDatabaseManager().getBlockDataController().createBlock(l, sf.getId());
        if (sf instanceof NetworkDirectional d)
            d.setDirection(
                    data.getBlockMenu(),
                    name.contains("MONITOR") ? BlockFace.NORTH : BlockFace.SELF);
    }

    private void topology() {
        put(5, 9, "BRIDGE");
        put(at(5, 9).add(0, 1, 0), "BRIDGE");
        put(3, 8, "NETWORK_WIRELESS_TRANSMITTER");
        put(3, 7, "NETWORK_WIRELESS_RECEIVER");
        put(2, 8, "BRIDGE");
    }

    private void disconnectBranch() {
        var at = at(3, 8);
        Slimefun.getDatabaseManager().getBlockDataController().removeBlock(at);
        NetworkController.wipeNetwork(at);
        io.github.sefiraat.networks.NetworkStorage.removeNode(at);
        at.getBlock().setType(Material.AIR);
        getLogger().info("Topology fixture disconnected branch at (3, 65, 8)");
    }

    private void build(Player p) {
        built = true;
        put(7, 8, "CONTROLLER");
        put(6, 8, "BRIDGE");
        put(5, 8, "CELL");
        put(6, 9, "GRID");
        put(6, 7, "MONITOR");
        put(6, 6, "EXPANSION_CARGO_STORAGE_UNIT_1");
        put(5, 7, "INPUT_ONLY_MONITOR");
        put(5, 6, "EXPANSION_CARGO_STORAGE_UNIT_1");
        put(7, 7, "CAPACITOR_1");
        put(8, 7, "POWER_DISPLAY");
        put(4, 8, "IMPORT");
        put(4, 7, "EXPORT");
        put(4, 9, "EXPANSION_ITEM_FLOW_VIEWER");
        put(10, 8, "CONTROLLER");
        put(11, 8, "CELL");
        put(10, 7, "GRID");
        put(8, 12, "CONTROLLER");
        put(7, 12, "MONITOR");
        put(9, 12, "MONITOR");
        put(7, 11, "EXPANSION_CARGO_STORAGE_UNIT_13");
        put(9, 11, "EXPANSION_CARGO_STORAGE_UNIT_13");
        for (int x : new int[] {7, 9}) {
            var location = at(x, 11);
            var data = DataStorage.createStorageUnitData(p, StorageUnitType.END_GAME_MAX, location);
            NetworksDrawer.addBlockInfo(location, data.getId(), false, false);
            NetworksDrawer.setStorageData(location, data);
            data.addStoredItem(new ItemStack(Material.GOLD_INGOT), 1_728_394_506, false);
        }
        at(9, 9).getBlock().setType(Material.CHEST);
        drawer(p, 6, Material.NETHER_STAR, 3);
        drawer(p, 5, Material.DIAMOND, 31);
        var cell = StorageCacheUtils.getMenu(at(5, 8));
        int i = 0;
        for (var m : Material.values()) {
            if (!m.isItem()
                    || m.isAir()
                    || m.name().startsWith("LEGACY_")
                    || m == Material.DIAMOND
                    || m == Material.NETHER_STAR
                    || m == Material.COPPER_INGOT
                    || m == Material.EMERALD
                    || m == Material.IRON_INGOT) continue;
            cell.replaceExistingItem(i++, new ItemStack(m));
            if (i == 46) break;
        }
        cell.replaceExistingItem(47, new ItemStack(Material.COPPER_INGOT, 8));
        cell.replaceExistingItem(48, SlimefunItem.getById("COPPER_INGOT").getItem().asQuantity(5));
        StorageCacheUtils.getMenu(at(11, 8))
                .replaceExistingItem(1, new ItemStack(Material.EMERALD, 17));
        power(1000);
        later(70, () -> check(p));
    }

    private void drawer(Player p, int x, Material m, int n) {
        var l = at(x, 6);
        StorageUnitData data = DataStorage.createStorageUnitData(p, StorageUnitType.TINY, l);
        NetworksDrawer.addBlockInfo(l, data.getId(), false, false);
        NetworksDrawer.setStorageData(l, data);
        data.addStoredItem(new ItemStack(m), n, false);
    }

    private void face(int x, int z, BlockFace face) {
        var at = at(x, z);
        ((NetworkDirectional) StorageCacheUtils.getSlimefunItem(at))
                .setDirection(StorageCacheUtils.getMenu(at), face);
    }

    // The two unpowered furnaces should still have visible routes. Supply power after clicking.
    private boolean lineBuilt;

    private void line() {
        lineBuilt = true;
        var cell = StorageCacheUtils.getMenu(at(5, 8));
        for (int i = 0; i < 49; i++) {
            var old = cell.getItemInSlot(i);
            if (old != null
                    && Set.of(Material.COBBLESTONE, Material.STONE, Material.SMOOTH_STONE)
                            .contains(old.getType())) cell.replaceExistingItem(i, null);
        }
        cell.replaceExistingItem(46, new ItemStack(Material.COBBLESTONE));
        var furnace = SlimefunItem.getById("ELECTRIC_FURNACE");
        for (int z : new int[] {5, 3}) {
            var target = at(3, z);
            target.getBlock().setType(furnace.getItem().getType(), false);
            Slimefun.getDatabaseManager()
                    .getBlockDataController()
                    .createBlock(target, furnace.getId());
            put(4, z + 1, "BRIDGE");
            put(3, z + 1, "PUSHER");
            face(3, z + 1, BlockFace.NORTH);
            StorageCacheUtils.getMenu(at(3, z + 1))
                    .replaceExistingItem(
                            24, new ItemStack(z == 5 ? Material.COBBLESTONE : Material.STONE));
            put(4, z, "GRABBER");
            face(4, z, BlockFace.WEST);
        }
        put(3, 7, "PUSHER");
        put(3, 8, "PUSHER");
        face(3, 8, BlockFace.EAST);
        put(4, 2, "GRABBER");
        face(4, 2, BlockFace.NORTH);
    }

    private void runLine() {
        for (int z : new int[] {5, 3}) {
            var furnace =
                    (io.github.thebusybiscuit.slimefun4.core.attributes.EnergyNetComponent)
                            StorageCacheUtils.getSlimefunItem(at(3, z));
            furnace.setCharge(at(3, z), furnace.getCapacity());
        }
    }

    private void singularity(Player player) {
        var machine = SlimefunItem.getById("SINGULARITY_CONSTRUCTOR_2");
        var target = at(7, 10);
        target.getBlock().setType(machine.getItem().getType(), false);
        var data =
                Slimefun.getDatabaseManager()
                        .getBlockDataController()
                        .createBlock(target, machine.getId());
        var menu = data.getBlockMenu();
        var template = new ItemStack(Material.IRON_INGOT);
        var insert = me.mrCookieSlime.Slimefun.api.item_transport.ItemTransportFlow.INSERT;
        var withdraw = me.mrCookieSlime.Slimefun.api.item_transport.ItemTransportFlow.WITHDRAW;
        getLogger()
                .info(
                        "Singularity ports input="
                                + Arrays.toString(
                                        menu.getPreset()
                                                .getSlotsAccessedByItemTransport(
                                                        menu, insert, template))
                                + " output="
                                + Arrays.toString(
                                        menu.getPreset()
                                                .getSlotsAccessedByItemTransport(
                                                        menu, withdraw, null)));
        if (machine.getResearch() != null)
            io.github.thebusybiscuit.slimefun4.api.player.PlayerProfile.get(
                    player, profile -> profile.setResearched(machine.getResearch(), true));
        put(7, 9, "PUSHER");
        face(7, 9, BlockFace.SOUTH);
        StorageCacheUtils.getMenu(at(7, 9)).replaceExistingItem(24, template);
        put(6, 10, "GRABBER");
        face(6, 10, BlockFace.EAST);
    }

    private void power(int joules) {
        var l = at(7, 7);
        ((NetworkPowerNode) StorageCacheUtils.getSlimefunItem(l)).setCharge(l, joules);
    }

    private void later(long ticks, Runnable task) {
        Bukkit.getScheduler().runTaskLater(this, task, ticks);
    }

    private void check(Player p) {
        NetworkRoot root = NetworkController.getNetworks().get(at(7, 8));
        var start = System.nanoTime();
        var map = root.getAllNetworkItemsLongTypeView();
        var time = System.nanoTime() - start;
        getLogger()
                .info(
                        "reference nodes="
                                + root.getNodeCount()
                                + " limit="
                                + root.getMaxNodes()
                                + " cells="
                                + root.getCells().size()
                                + " grids="
                                + root.getGrids().size()
                                + " drawers="
                                + root.getOutputAbleCargoStorageUnitDatas().size()
                                + " power="
                                + root.getRootPower()
                                + " items="
                                + map.size()
                                + " star="
                                + map.get(new ItemStack(Material.NETHER_STAR))
                                + " diamond="
                                + map.get(new ItemStack(Material.DIAMOND))
                                + " readUs="
                                + time / 1000
                                + " canUse="
                                + StorageCacheUtils.getSlimefunItem(at(7, 8)).canUse(p, false));
    }

    @EventHandler
    public void ready(NetworkRootReadyEvent e) {
        if (e.getRoot().getController().getBlockX() == 7 && roots.incrementAndGet() <= 9)
            getLogger()
                    .info(
                            "root="
                                    + System.identityHashCode(e.getRoot())
                                    + " thread="
                                    + Thread.currentThread().getName()
                                    + " async="
                                    + e.isAsynchronous()
                                    + " nodes="
                                    + e.getRoot().getNodeCount()
                                    + " power="
                                    + e.getRoot().getRootPower());
    }

    @EventHandler
    public void join(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        later(
                10,
                () -> {
                    if (!built) build(p);
                    if (p.getName().equals("TopologyTest")) topology();
                    if (p.getName().equals("SingularityTest")) singularity(p);
                    if (p.getName().equals("LineTest") && !lineBuilt) line();
                    if (p.getName().equals("Chunks")) {
                        // Only this fixture loads the distant branch during setup.
                        for (int x = 1; x <= 9; x++) world.addPluginChunkTicket(x, 0, this);
                        put(11, 11, "CONTROLLER");
                        for (int x = 12; x <= 144; x++) put(x, 11, "BRIDGE");
                        put(145, 11, "CELL");
                        StorageCacheUtils.getMenu(at(145, 11))
                                .replaceExistingItem(0, new ItemStack(Material.QUARTZ, 23));
                        later(
                                200,
                                () -> {
                                    // Adjacent tickets can retain the last chunk as a neighbour.
                                    world.removePluginChunkTickets(this);
                                    for (int x = 9; x >= 5; x--) world.unloadChunkRequest(x, 0);
                                });
                        later(
                                600,
                                () ->
                                        getLogger()
                                                .info(
                                                        "remote chunk loaded="
                                                                + world.isChunkLoaded(9, 0)));
                    }
                    p.teleport(new Location(world, 8.5, 65, 10.5, 155, 23));
                    p.getInventory().clear();
                    getLogger()
                            .info(
                                    "join op="
                                            + p.isOp()
                                            + " export="
                                            + p.hasPermission("slimeaddition.bridge.export")
                                            + " mode="
                                            + p.getGameMode());
                });
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void deny(PlayerInteractEvent e) {
        if (e.getPlayer().getName().equals("Restricted")) e.setCancelled(true);
    }

    @EventHandler
    public void unloaded(org.bukkit.event.world.ChunkUnloadEvent event) {
        if (event.getWorld() == world
                && event.getChunk().getX() == 9
                && event.getChunk().getZ() == 0) getLogger().info("remote chunk unloaded");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void click(PlayerInteractEvent e) {
        if (e.getPlayer().getName().equals("Limits")
                && e.getClickedBlock() != null
                && e.getClickedBlock().getLocation().equals(at(10, 8))
                && e.getHand() == org.bukkit.inventory.EquipmentSlot.HAND) {
            var p = e.getPlayer();
            if (++limitClicks == 1) {
                later(57, () -> p.teleport(new Location(world, 1.5, 65, 13.5)));
                later(88, () -> p.teleport(new Location(world, 8.5, 65, 10.5)));
            } else {
                later(57, () -> p.teleport(Bukkit.getWorlds().get(1).getSpawnLocation()));
            }
        }
        if (e.getPlayer().getName().equals("Probe")
                && e.getClickedBlock() != null
                && e.getClickedBlock().getLocation().equals(at(8, 7))) {
            later(
                    47,
                    () ->
                            e.getPlayer()
                                    .getInventory()
                                    .setItemInMainHand(
                                            SlimefunItem.getById("NTW_PROBE").getItem().clone()));
        }
        if (e.getHand() == org.bukkit.inventory.EquipmentSlot.HAND
                && e.getClickedBlock() != null
                && e.getClickedBlock().getLocation().equals(at(7, 8))
                && e.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) {
            var p = e.getPlayer();
            if (p.getName().equals("TopologyTest")) later(180, this::disconnectBranch);
            if (p.getName().equals("LineTest")
                    && e.getClickedBlock().getLocation().equals(at(7, 8))) {
                later(
                        60,
                        () -> {
                            var furnace = SlimefunItem.getById("ELECTRIC_FURNACE");
                            var profile =
                                    io.github.thebusybiscuit.slimefun4.api.player.PlayerProfile
                                            .find(p)
                                            .orElseThrow();
                            boolean before = furnace.canUse(p, false);
                            profile.setResearched(furnace.getResearch(), true);
                            getLogger()
                                    .info(
                                            "test furnace canUse="
                                                    + before
                                                    + " -> "
                                                    + furnace.canUse(p, false)
                                                    + " op="
                                                    + p.isOp());
                        });
                later(155, () -> getLogger().info("powering two test furnaces"));
                for (int delay = 155; delay <= 740; delay += 20) later(delay, this::runLine);
                later(275, () -> face(3, 6, BlockFace.SELF));
                later(800, () -> p.addAttachment(this, "slimeaddition.bridge.analyze", false, 80));
            }
            if (p.getName().equals("SafeSample")) {
                // Synthetic provider capability, deliberately separate from the native ArrayList
                // trial.
                NetworkController.enableRecord(at(7, 8));
                var list =
                        new java.util.concurrent.CopyOnWriteArrayList<
                                com.balugaq.netex.api.data.ItemFlowRecord.TransportAction>();
                long now = System.currentTimeMillis();
                for (long delta : new long[] {50, 50, -40})
                    list.add(
                            new com.balugaq.netex.api.data.ItemFlowRecord.TransportAction(
                                    at(4, 8), delta, now));
                list.add(
                        new com.balugaq.netex.api.data.ItemFlowRecord.TransportAction(
                                at(4, 8), 1000, now - 61000));
                NetworkController.getRecords()
                        .get(at(7, 8))
                        .getActions()
                        .put(new ItemStack(Material.IRON_INGOT), list);
                later(134, () -> NetworkController.disableRecord(at(7, 8)));
            }
            if (p.getName().equals("FlowTest")) {
                NetworkController.enableRecord(at(7, 8));
                later(
                        30,
                        () -> {
                            var root = NetworkController.getNetworks().get(at(7, 8));
                            var iron = new ItemStack(Material.IRON_INGOT);
                            root.addItemStack0(at(4, 8), iron.asQuantity(50));
                            root.addItemStack0(at(4, 8), iron.asQuantity(50));
                            var taken =
                                    root.getItemStack0(
                                            at(4, 7),
                                            new io.github.sefiraat.networks.network.stackcaches
                                                    .ItemRequest(iron, 40));
                            var actions = root.getItemFlowRecord().getActions().get(iron);
                            getLogger()
                                    .info(
                                            "controlled iron taken="
                                                    + taken.getAmount()
                                                    + " list="
                                                    + actions.getClass()
                                                    + " signed="
                                                    + actions.stream()
                                                            .map(a -> a.amount())
                                                            .toList());
                            power(0);
                        });
                later(
                        110,
                        () -> {
                            NetworkController.disableRecord(at(7, 8));
                            power(750);
                        });
                later(180, () -> p.addAttachment(this, "slimeaddition.bridge.analyze", false, 80));
            }
            if (p.getName().equals("BreakTest"))
                later(
                        65,
                        () -> {
                            Slimefun.getDatabaseManager()
                                    .getBlockDataController()
                                    .removeBlock(at(7, 8));
                            at(7, 8).getBlock().setType(Material.AIR);
                        });
        }
        if (e.getClickedBlock() != null)
            getLogger()
                    .info(
                            "click="
                                    + e.getAction()
                                    + " hand="
                                    + e.getHand()
                                    + " use="
                                    + e.useInteractedBlock()
                                    + " id="
                                    + (StorageCacheUtils.getSlimefunItem(
                                                            e.getClickedBlock().getLocation())
                                                    == null
                                            ? "normal"
                                            : StorageCacheUtils.getSlimefunItem(
                                                            e.getClickedBlock().getLocation())
                                                    .getId()));
    }
}

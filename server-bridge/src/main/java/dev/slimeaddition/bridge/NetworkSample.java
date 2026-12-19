package dev.slimeaddition.bridge;

import static dev.slimeaddition.protocol.AnalyzerWire.MAX_ROWS;

import com.balugaq.netex.api.data.ItemFlowRecord;
import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;
import com.ytdd9527.networksexpansion.implementation.machines.unit.NetworksDrawer;

import dev.slimeaddition.protocol.AnalyzerWire.Row;

import io.github.sefiraat.networks.network.NetworkRoot;
import io.github.sefiraat.networks.network.NodeType;
import io.github.sefiraat.networks.slimefun.network.NetworkDirectional;
import io.github.sefiraat.networks.slimefun.network.NetworkObject;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Ephemeral main-thread preflight. Never persist menus, Bukkit items, roots or access decisions.
 */
record NetworkSample(
        Map<String, Integer> types,
        Map<Location, SlimefunItem> devices,
        List<Location> ports,
        String issue) {
    record Data(String issue, String flow, List<Row> rows) {}

    static final class Unavailable extends RuntimeException {
        Unavailable(String reason) {
            super(reason);
        }
    }

    private static boolean bordersUnloadedChunk(Location l) {
        var world = l.getWorld();
        int x = l.getBlockX(), z = l.getBlockZ();
        return ((x & 15) == 0 && !world.isChunkLoaded((x - 1) >> 4, z >> 4))
                || ((x & 15) == 15 && !world.isChunkLoaded((x + 1) >> 4, z >> 4))
                || ((z & 15) == 0 && !world.isChunkLoaded(x >> 4, (z - 1) >> 4))
                || ((z & 15) == 15 && !world.isChunkLoaded(x >> 4, (z + 1) >> 4));
    }

    static NetworkSample inspect(NetworkRoot root) {
        Map<Location, SlimefunItem> devices = new HashMap<>();
        List<Location> ports = new ArrayList<>();
        Map<String, Integer> types = new TreeMap<>();
        String issue =
                root.isOverburdened() || root.getNodeCount() >= root.getMaxNodes()
                        ? "节点达到上限，覆盖不完整"
                        : "";
        for (var location : root.getNodeLocations()) {
            if (!location.isChunkLoaded()) throw new Unavailable("节点所在区块已卸载");
            if (bordersUnloadedChunk(location)) issue = "相邻区块未加载，无法核实覆盖范围";
            var block = StorageCacheUtils.getBlock(location);
            if (block == null
                    || block.isPendingRemove()
                    || !block.isDataLoaded()
                    || !(SlimefunItem.getById(block.getSfId()) instanceof NetworkObject node))
                throw new Unavailable("节点已变更或数据未加载，请重新右键");
            devices.put(location, node);
            var type = node.getNodeType();
            types.merge(type.name(), 1, Integer::sum);
            switch (type) {
                case PUSHER,
                        GRABBER,
                        IMPORT,
                        EXPORT,
                        ADVANCED_IMPORT,
                        ADVANCED_EXPORT,
                        TRANSFER,
                        TRANSFER_PUSHER,
                        TRANSFER_GRABBER,
                        LINE_TRANSFER_VANILLA_PUSHER,
                        LINE_TRANSFER_VANILLA_GRABBER ->
                        ports.add(location);
            }
            if ((type == NodeType.CELL
                            || type == NodeType.CRAFTER
                            || type == NodeType.GREEDY_BLOCK
                            || type == NodeType.ADVANCED_GREEDY_BLOCK)
                    && block.getBlockMenu() == null) issue = "存储菜单未就绪";
            if (type != NodeType.STORAGE_MONITOR && type != NodeType.OUTPUT_ONLY_MONITOR) continue;
            var face = NetworkDirectional.getSelectedFace(location);
            if (face == null || face == BlockFace.SELF) {
                issue = "监控器方向未设置";
                continue;
            }
            var target = location.clone().add(face.getDirection());
            if (!target.isChunkLoaded()) {
                issue = "监控器目标区块未加载";
                continue;
            }
            var storage = StorageCacheUtils.getBlock(target);
            if (storage == null
                    || storage.isPendingRemove()
                    || !storage.isDataLoaded()
                    || storage.getBlockMenu() == null) {
                issue = "监控器目标不可用";
                continue;
            }
            var item = SlimefunItem.getById(storage.getSfId());
            if (item instanceof NetworksDrawer && NetworksDrawer.getStorageData(target) == null)
                issue = "抽屉尚未就绪";
            devices.put(target, item);
        }
        return new NetworkSample(types, devices, ports, issue);
    }

    boolean authorized(Player player) {
        return devices.entrySet().stream()
                .allMatch(e -> NetworkAnalyzer.allowed(player, e.getKey(), e.getValue()));
    }

    Data read(NetworkRoot root) {
        String flow = root.isRecordFlow() ? "已开启 · 暂无可核实记录" : "记录关闭";
        if (!issue.isEmpty()) return new Data(issue, flow, List.of());
        var rows = new TreeMap<String, Row>();
        try {
            // Same output-only selection as grid/probe. Never add the constituent drawers a second
            // time.
            // Build a fresh local result instead of traversing an older root-level view.
            var inventory = root.getAllNetworkItemsLongType();
            if (!devices.keySet().containsAll(root.getOutputAbleCargoStorageUnitDatas().values())
                    || root.getOutputAbleBarrels().stream()
                            .anyMatch(b -> !devices.containsKey(b.getLocation())))
                return new Data("存储范围已变化，请等待下一轮", flow, List.of());
            if (inventory.size() > MAX_ROWS)
                return new Data("超过 " + MAX_ROWS + " 项，无法完整读取", flow, List.of());
            inventory.forEach(
                    (stack, count) -> {
                        if (count < 0) throw new ArithmeticException();
                        if (count > 0) merge(rows, stack, count, 0, 0);
                    });
        } catch (ArithmeticException bad) {
            return new Data("数量超出 64 位范围", flow, List.of());
        } catch (RuntimeException ex) {
            return new Data("库存读取失败，请等待下一轮", flow, List.of());
        }
        if (root.isRecordFlow()) {
            var record = root.getItemFlowRecord();
            if (record == null) flow = "已开启 · 记录对象未就绪";
            else {
                var withFlow = new TreeMap<>(rows);
                try {
                    flow = readFlow(record, withFlow);
                    if (flow == null)
                        return new Data("", "近 60 秒 · 仅已记录路径", List.copyOf(withFlow.values()));
                } catch (RuntimeException invalid) {
                    flow = "已开启 · 记录变化或数量溢出";
                }
            }
        }
        return new Data("", flow, List.copyOf(rows.values()));
    }

    // Return a reason if no complete, safe copy of the recorded window can be published.
    private String readFlow(ItemFlowRecord record, Map<String, Row> rows) {
        long now = System.currentTimeMillis();
        int seen = 0, matched = 0;
        for (var entry : record.getActions().entrySet()) {
            // 2.1.123 publishes an appendable ArrayList. A concurrent outer map does not protect
            // it.
            if (!(entry.getValue() instanceof CopyOnWriteArrayList<?>))
                return "取出可能漏记 · 插件未提供线程安全的快照";
            long added = 0, taken = 0;
            for (var action : entry.getValue()) {
                if (++seen > 131072) return "已开启 · 记录过多";
                if (action.milliSecond() < now - 60000 || action.milliSecond() > now) continue;
                if (!devices.containsKey(action.accessor())) return "已开启 · 访问位置无法核实";
                if (action.amount() > 0) added = Math.addExact(added, action.amount());
                else taken = Math.subtractExact(taken, action.amount());
                matched++;
            }
            if (added != 0 || taken != 0) merge(rows, entry.getKey(), 0, added, taken);
            if (rows.size() > MAX_ROWS) return "已开启 · 记录种类过多";
        }
        return matched == 0 ? "已开启 · 近 60 秒无可用样本" : null;
    }

    private static void merge(
            Map<String, Row> rows, ItemStack stack, long count, long added, long taken) {
        String base = stack.getType().getKey().toString();
        String id = base, name = "";
        var sf = SlimefunItem.getByItem(stack);
        if (sf != null && sf.getId().strip().matches("[A-Za-z0-9_./-]{1,160}")) {
            id = "slimefun:" + sf.getId().strip().toLowerCase(Locale.ROOT);
            name = sf.getItemName();
        } else if (stack.hasItemMeta()) {
            try {
                var hash =
                        MessageDigest.getInstance("SHA-256")
                                .digest(stack.asQuantity(1).serializeAsBytes());
                id = "custom:" + HexFormat.of().formatHex(hash);
                name = stack.getItemMeta().getDisplayName();
            } catch (NoSuchAlgorithmException impossible) {
                throw new IllegalStateException(impossible);
            }
        }
        name =
                ChatColor.stripColor(Objects.toString(name, ""))
                        .replaceAll("\\p{Cntrl}", " ")
                        .strip();
        if (name.length() > 60) name = name.substring(0, 60);
        var prev = rows.get(id);
        if (prev != null) {
            count = Math.addExact(count, prev.count());
            added = Math.addExact(added, prev.in());
            taken = Math.addExact(taken, prev.out());
        }
        rows.put(id, new Row(id, name, base, count, added, taken));
    }
}

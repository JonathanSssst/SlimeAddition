package dev.slimeaddition.bridge;

import static dev.slimeaddition.protocol.AnalyzerWire.MAX_ROWS;

import dev.slimeaddition.protocol.AnalyzerWire.Device;

import io.github.sefiraat.networks.network.NetworkNode;
import io.github.sefiraat.networks.network.NetworkRoot;
import io.github.sefiraat.networks.slimefun.network.NetworkObject;

import org.bukkit.ChatColor;
import org.bukkit.Location;

import java.util.*;

/** Copies the published Networks discovery tree using the same authorized scope as the overview. */
record NetworkTopology(List<Device> devices, String issue) {
    private record Branch(NetworkNode node, int parent) {}

    static NetworkTopology read(NetworkRoot root, NetworkSample scope) {
        int count = root.getNodeCount();
        if (count > MAX_ROWS) return unavailable("设备超过 " + MAX_ROWS + " 台，暂无法显示拓扑");

        var devices = new ArrayList<Device>(count);
        var visited = new HashSet<Location>();
        var queue = new ArrayDeque<Branch>();
        queue.add(new Branch(root, -1));
        while (!queue.isEmpty()) {
            var branch = queue.removeFirst();
            var node = branch.node();
            var at = node.getNodePosition();
            if (!visited.add(at)
                    || devices.size() == count
                    || !root.getNodeLocations().contains(at)
                    || !(scope.devices().get(at) instanceof NetworkObject item)
                    || item.getNodeType() != node.getNodeType())
                return unavailable("设备或支路正在变更，等待下一轮");
            int index = devices.size();
            devices.add(
                    new Device(
                            at.getBlockX(),
                            at.getBlockY(),
                            at.getBlockZ(),
                            branch.parent(),
                            node.getNodeType().name(),
                            item.getId(),
                            displayName(item)));
            // Stable order across root rebuilds, even when the backing sets iterate differently.
            node.getChildrenNodes().stream()
                    .sorted(
                            Comparator.comparingInt(
                                            (NetworkNode n) -> n.getNodePosition().getBlockX())
                                    .thenComparingInt(n -> n.getNodePosition().getBlockY())
                                    .thenComparingInt(n -> n.getNodePosition().getBlockZ()))
                    .forEach(child -> queue.add(new Branch(child, index)));
        }
        if (devices.size() != count) return unavailable("设备清单与当前网络不一致");
        return new NetworkTopology(List.copyOf(devices), scope.issue());
    }

    private static NetworkTopology unavailable(String issue) {
        return new NetworkTopology(List.of(), issue);
    }

    private static String displayName(NetworkObject item) {
        String name = ChatColor.stripColor(item.getItemName());
        if (name == null || name.isBlank()) return item.getId();
        name = name.replaceAll("\\p{Cntrl}", " ").strip();
        return name.substring(
                0, name.offsetByCodePoints(0, Math.min(55, name.codePointCount(0, name.length()))));
    }
}

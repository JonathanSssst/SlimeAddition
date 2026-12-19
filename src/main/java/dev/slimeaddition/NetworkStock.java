package dev.slimeaddition;

import java.util.*;
import java.util.regex.Pattern;

/** NetworksExpansion 2.1.123 zh-CN menu metadata. Never guess from the icon stack size. */
final class NetworkStock {
    static final String SOURCE = "Networks";
    enum Kind { GRID, DRAWER, MANAGER, OTHER }
    record Amount(long value, int line) {}
    private static final Pattern COLOR = Pattern.compile("(?i)§[0-9a-fk-orx]");
    private static final String INTEGER = "([0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)";
    private static final Pattern GRID = Pattern.compile("数量[:：]\\s*" + INTEGER);
    private static final Pattern DRAWER = Pattern.compile("存储数量[:：]\\s*" + INTEGER + "\\s*/\\s*" + INTEGER);

    static String clean(String text) {
        return COLOR.matcher(text).replaceAll("").replace('\u00a0', ' ').strip();
    }

    static Kind kind(String title) {
        String name = clean(title).toLowerCase(Locale.ROOT);
        if (name.contains("抽屉管理") || name.contains("量子存储管理") || name.contains("drawer manager"))
            return Kind.MANAGER;
        if (name.contains("升级台") || name.contains("指南") || name.contains("逻辑链接")) return Kind.OTHER;
        if (name.contains("网络抽屉") || name.contains("network drawer")) return Kind.DRAWER;
        if (name.contains("网格") || name.contains("network grid")) return Kind.GRID;
        return Kind.OTHER;
    }

    static boolean displaySlot(Kind kind, String title, int slot) {
        if (kind != Kind.GRID) return kind == Kind.DRAWER;
        if (slot < 0 || slot >= 54) return false;
        int x = slot % 9, y = slot / 9;
        if (title.contains("智能") && title.contains("合成")) return x >= 4 && x < 8 && y < 4;
        if (title.contains("合成")) return x < 5 && (title.contains("高级") || y > 0 && y < 5);
        return x < 8;
    }

    static Optional<Amount> read(Kind kind, List<String> lore) {
        if (kind != Kind.GRID && kind != Kind.DRAWER) return Optional.empty();
        // The grid appends a blank separator and its own count after original item lore.
        // Only the final quantity field can be authoritative, even if invalid.
        for (int i = lore.size() - 1; i >= 0; i--) {
            String line = clean(lore.get(i));
            if (!line.startsWith(kind == Kind.GRID ? "数量" : "存储数量")) continue;
            var match = (kind == Kind.GRID ? GRID : DRAWER).matcher(line);
            if (!match.matches()) return Optional.empty();
            try {
                long value = Long.parseLong(match.group(1).replace(",", ""));
                if (kind == Kind.DRAWER && value > Long.parseLong(match.group(2).replace(",", "")))
                    return Optional.empty();
                return Optional.of(new Amount(value, i));
            } catch (NumberFormatException overflow) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    private NetworkStock() {}
}

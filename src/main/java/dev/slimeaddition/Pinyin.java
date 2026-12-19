package dev.slimeaddition;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

final class Pinyin {
    private static final Map<String, String> HANZI;
    static {
        try (var stream = Pinyin.class.getResourceAsStream("/assets/slimeaddition2/pinyin.json")) {
            if (stream == null) throw new IllegalStateException("缺少拼音索引");
            HANZI = Map.copyOf(new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8),
                    new TypeToken<Map<String,String>>() {}.getType()));
        } catch (Exception error) {
            throw new ExceptionInInitializerError(error);
        }
    }

    private Pinyin() {}

    static String full(String value) {
        var out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            String character = value.substring(i, i + 1);
            out.append(HANZI.getOrDefault(character, character));
        }
        return out.toString().toLowerCase(Locale.ROOT);
    }

    static String initials(String value) {
        var out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            String character = value.substring(i, i + 1);
            String syllable = HANZI.get(character);
            out.append(syllable == null || syllable.isEmpty() ? character : syllable.charAt(0));
        }
        return out.toString().toLowerCase(Locale.ROOT);
    }

    static boolean matches(String query, String value) {
        String needle = normalize(query);
        if (needle.isEmpty()) return true;
        String text = value.toLowerCase(Locale.ROOT);
        if (text.contains(needle)) return true;
        return full(value).contains(needle) || initials(value).contains(needle);
    }

    private static String normalize(String value) {
        return value.strip().toLowerCase(Locale.ROOT).replaceAll("[\s'’·_-]+", "");
    }
}

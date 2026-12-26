package it.cronosmc.auctionhouse;

import org.bukkit.ChatColor;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextFormatter {
    private static final Pattern HEX_PATTERN = Pattern.compile("&#([0-9A-Fa-f]{6})|#([0-9A-Fa-f]{6})");
    private static final Map<Character, String> SMALL_CAPS = Map.ofEntries(
            Map.entry('a', "ᴀ"), Map.entry('b', "ʙ"), Map.entry('c', "ᴄ"), Map.entry('d', "ᴅ"),
            Map.entry('e', "ᴇ"), Map.entry('f', "ꜰ"), Map.entry('g', "ɢ"), Map.entry('h', "ʜ"),
            Map.entry('i', "ɪ"), Map.entry('j', "ᴊ"), Map.entry('k', "ᴋ"), Map.entry('l', "ʟ"),
            Map.entry('m', "ᴍ"), Map.entry('n', "ɴ"), Map.entry('o', "ᴏ"), Map.entry('p', "ᴘ"),
            Map.entry('q', "ǫ"), Map.entry('r', "ʀ"), Map.entry('s', "ꜱ"), Map.entry('t', "ᴛ"),
            Map.entry('u', "ᴜ"), Map.entry('v', "ᴠ"), Map.entry('w', "ᴡ"), Map.entry('x', "x"),
            Map.entry('y', "ʏ"), Map.entry('z', "ᴢ"),
            Map.entry('A', "ᴀ"), Map.entry('B', "ʙ"), Map.entry('C', "ᴄ"), Map.entry('D', "ᴅ"),
            Map.entry('E', "ᴇ"), Map.entry('F', "ꜰ"), Map.entry('G', "ɢ"), Map.entry('H', "ʜ"),
            Map.entry('I', "ɪ"), Map.entry('J', "ᴊ"), Map.entry('K', "ᴋ"), Map.entry('L', "ʟ"),
            Map.entry('M', "ᴍ"), Map.entry('N', "ɴ"), Map.entry('O', "ᴏ"), Map.entry('P', "ᴘ"),
            Map.entry('Q', "ǫ"), Map.entry('R', "ʀ"), Map.entry('S', "ꜱ"), Map.entry('T', "ᴛ"),
            Map.entry('U', "ᴜ"), Map.entry('V', "ᴠ"), Map.entry('W', "ᴡ"), Map.entry('X', "x"),
            Map.entry('Y', "ʏ"), Map.entry('Z', "ᴢ")
    );

    private TextFormatter() {}

    public static String format(String value) {
        if (value == null || value.isEmpty()) return "";
        return ChatColor.translateAlternateColorCodes('&', translateHex(smallCaps(value)));
    }

    public static String smallCaps(String value) {
        if (value == null || value.isEmpty()) return "";
        StringBuilder result = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            result.append(SMALL_CAPS.getOrDefault(value.charAt(i), String.valueOf(value.charAt(i))));
        }
        return result.toString();
    }

    private static String translateHex(String value) {
        Matcher matcher = HEX_PATTERN.matcher(value);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            String hex = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            matcher.appendReplacement(result, Matcher.quoteReplacement(ChatColor.of("#" + hex).toString()));
        }
        matcher.appendTail(result);
        return result.toString();
    }
}

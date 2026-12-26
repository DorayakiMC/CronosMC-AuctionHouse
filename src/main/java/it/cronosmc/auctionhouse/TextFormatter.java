package it.cronosmc.auctionhouse;

import org.bukkit.ChatColor;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextFormatter {
    private static final Pattern HEX_PATTERN = Pattern.compile("&#([0-9A-Fa-f]{6})|#([0-9A-Fa-f]{6})");
    private static final Pattern TAG_HEX_PATTERN = Pattern.compile("<#([0-9A-Fa-f]{6})>");
    private static final Pattern GRADIENT_PATTERN =
            Pattern.compile("<gradient:#([0-9A-Fa-f]{6}):#([0-9A-Fa-f]{6})>(.*?)</gradient>",
                    Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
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
        return ChatColor.translateAlternateColorCodes('&',
                translateHex(smallCapsOutsidePlaceholders(applyGradients(value))));
    }

    public static String smallCaps(String value) {
        if (value == null || value.isEmpty()) return "";
        return smallCapsOutsidePlaceholders(value);
    }

    private static String smallCapsOutsidePlaceholders(String value) {
        StringBuilder result = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (character == '{') {
                int end = value.indexOf('}', i);
                if (end >= 0) {
                    result.append(value, i, end + 1);
                    i = end;
                    continue;
                }
            }
            if (character == '&' && i + 1 < value.length()) {
                result.append(character).append(value.charAt(++i));
                continue;
            }
            if (character == '<') {
                int end = value.indexOf('>', i);
                if (end >= 0) {
                    result.append(value, i, end + 1);
                    i = end;
                    continue;
                }
            }
            result.append(SMALL_CAPS.getOrDefault(character, String.valueOf(character)));
        }
        return result.toString();
    }

    private static String applyGradients(String value) {
        Matcher matcher = GRADIENT_PATTERN.matcher(value);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(result,
                    Matcher.quoteReplacement(gradient(matcher.group(3), matcher.group(1), matcher.group(2))));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static String gradient(String text, String startHex, String endHex) {
        int[] start = parseHex(startHex);
        int[] end = parseHex(endHex);
        StringBuilder result = new StringBuilder();
        int length = text.length();
        for (int i = 0; i < length; i++) {
            char character = text.charAt(i);
            if (character == '{') {
                int endIndex = text.indexOf('}', i);
                if (endIndex >= 0) {
                    result.append(text, i, endIndex + 1);
                    i = endIndex;
                    continue;
                }
            }
            double ratio = length == 1 ? 0.0 : (double) i / (length - 1);
            int red = (int) Math.round(start[0] + (end[0] - start[0]) * ratio);
            int green = (int) Math.round(start[1] + (end[1] - start[1]) * ratio);
            int blue = (int) Math.round(start[2] + (end[2] - start[2]) * ratio);
            result.append(String.format("&#%02X%02X%02X", red, green, blue)).append(character);
        }
        return result.toString();
    }

    private static int[] parseHex(String hex) {
        return new int[]{
                Integer.parseInt(hex.substring(0, 2), 16),
                Integer.parseInt(hex.substring(2, 4), 16),
                Integer.parseInt(hex.substring(4, 6), 16)
        };
    }

    private static String translateHex(String value) {
        Matcher tagMatcher = TAG_HEX_PATTERN.matcher(value);
        StringBuffer tagged = new StringBuffer();
        while (tagMatcher.find()) {
            tagMatcher.appendReplacement(tagged,
                    Matcher.quoteReplacement(hexLegacy(tagMatcher.group(1))));
        }
        tagMatcher.appendTail(tagged);

        Matcher matcher = HEX_PATTERN.matcher(tagged.toString());
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            String hex = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            matcher.appendReplacement(result, Matcher.quoteReplacement(hexLegacy(hex)));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static String hexLegacy(String hex) {
        StringBuilder result = new StringBuilder("§x");
        for (char character : hex.toLowerCase().toCharArray()) {
            result.append('§').append(character);
        }
        return result.toString();
    }
}

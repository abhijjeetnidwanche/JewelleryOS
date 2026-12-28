package com.Genexa.JewelleryOS_backend.products;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dependency-free HTML sanitizer and JSON string-list helper for rich product descriptions,
 * matching the Firqui Jewels allowed-tag subset without external HTML parser dependencies.
 */
public final class ProductRichTextSanitizer {

    private static final Set<String> ALLOWED_TAGS = Set.of(
        "b", "strong", "i", "em", "u", "br", "p", "div", "ul", "ol", "li"
    );
    private static final Set<String> VOID_TAGS = Set.of("br");
    private static final Set<String> DROP_CONTENT_TAGS = Set.of(
        "script", "style", "iframe", "object", "embed", "template", "noscript"
    );
    private static final Pattern TAG_PATTERN = Pattern.compile("<(/?)([A-Za-z][A-Za-z0-9]*)\\b[^>]*?(/?)>");

    private ProductRichTextSanitizer() {}

    public static String plainText(String value) {
        if (value == null) return null;
        String stripped = stripBlockedBlocks(value)
            .replaceAll("<[^>]+>", " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replaceAll("\\s+", " ")
            .trim();
        return stripped.isEmpty() ? null : stripped;
    }

    public static String richText(String html) {
        if (html == null) return null;
        String withoutBlocked = stripBlockedBlocks(html);
        Matcher m = TAG_PATTERN.matcher(withoutBlocked);
        StringBuilder out = new StringBuilder();
        int last = 0;
        while (m.find()) {
            out.append(escapeText(withoutBlocked.substring(last, m.start())));
            boolean closing = "/".equals(m.group(1));
            String tag = m.group(2).toLowerCase(Locale.ROOT);
            if (ALLOWED_TAGS.contains(tag)) {
                if (closing) {
                    if (!VOID_TAGS.contains(tag)) {
                        out.append("</").append(tag).append('>');
                    }
                } else {
                    out.append('<').append(tag).append('>');
                }
            }
            last = m.end();
        }
        out.append(escapeText(withoutBlocked.substring(last)));
        String clean = out.toString().trim();
        return plainText(clean) == null ? null : clean;
    }

    public static String toJsonArray(List<String> values) {
        if (values == null || values.isEmpty()) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (String v : values) {
            if (v == null) continue;
            if (!first) sb.append(',');
            first = false;
            sb.append('"');
            for (int i = 0; i < v.length(); i++) {
                char c = v.charAt(i);
                switch (c) {
                    case '"' -> sb.append("\\\"");
                    case '\\' -> sb.append("\\\\");
                    case '\b' -> sb.append("\\b");
                    case '\f' -> sb.append("\\f");
                    case '\n' -> sb.append("\\n");
                    case '\r' -> sb.append("\\r");
                    case '\t' -> sb.append("\\t");
                    default -> {
                        if (c < 0x20) {
                            sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                        } else {
                            sb.append(c);
                        }
                    }
                }
            }
            sb.append('"');
        }
        sb.append(']');
        return sb.toString();
    }

    public static List<String> fromJsonArray(String json) {
        List<String> result = new ArrayList<>();
        if (json == null || json.isBlank()) {
            return result;
        }
        String s = json.trim();
        if (!s.startsWith("[") || !s.endsWith("]")) {
            return result;
        }
        int i = 1;
        int end = s.length() - 1;
        while (i < end) {
            while (i < end && (Character.isWhitespace(s.charAt(i)) || s.charAt(i) == ',')) {
                i++;
            }
            if (i >= end) break;
            if (s.charAt(i) != '"') {
                break;
            }
            i++;
            StringBuilder item = new StringBuilder();
            boolean closed = false;
            while (i < end) {
                char c = s.charAt(i++);
                if (c == '"') {
                    closed = true;
                    break;
                }
                if (c == '\\' && i < end) {
                    char esc = s.charAt(i++);
                    switch (esc) {
                        case '"', '\\', '/' -> item.append(esc);
                        case 'b' -> item.append('\b');
                        case 'f' -> item.append('\f');
                        case 'n' -> item.append('\n');
                        case 'r' -> item.append('\r');
                        case 't' -> item.append('\t');
                        case 'u' -> {
                            if (i + 4 <= end) {
                                try {
                                    item.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                                    i += 4;
                                } catch (NumberFormatException ignored) {
                                    item.append("\\u");
                                }
                            }
                        }
                        default -> item.append(esc);
                    }
                } else {
                    item.append(c);
                }
            }
            if (closed) {
                String text = item.toString().trim();
                if (!text.isEmpty()) {
                    result.add(text);
                }
            }
        }
        return result;
    }

    private static String stripBlockedBlocks(String input) {
        String out = input;
        for (String tag : DROP_CONTENT_TAGS) {
            out = out.replaceAll("(?is)<" + tag + "\\b[^>]*>.*?</" + tag + ">", " ");
            out = out.replaceAll("(?is)<" + tag + "\\b[^>]*/>", " ");
        }
        return out;
    }

    private static String escapeText(String text) {
        if (text == null || text.isEmpty()) return "";
        // Decode existing basic entities first so we don't double-escape &amp; -> &amp;amp;
        String decoded = text
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'");
        return decoded
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;");
    }
}

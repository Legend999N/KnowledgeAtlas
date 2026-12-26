package com.example.knowledgeatlas.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.knowledgeatlas.models.RoadmapNode;
import com.example.knowledgeatlas.models.Topic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Dependency-free parser and validator for .atlas.json roadmap files and bundled templates.
 * Pure Java so it executes cleanly in JVM unit tests without Android org.json stubs.
 */
public final class RoadmapJsonUtils {

    public static final int CURRENT_SCHEMA_VERSION = 1;
    public static final int MAX_NODES = 1000;
    public static final int MAX_DEPTH = 16;

    private RoadmapJsonUtils() {}

    @NonNull
    public static RoadmapNode.RoadmapDocument parseRoadmap(@NonNull String json) throws RoadmapFormatException {
        String trimmed = json.trim();
        if (trimmed.isEmpty()) {
            throw new RoadmapFormatException("Roadmap file is empty.");
        }
        // Strip UTF-8 BOM if present
        if (trimmed.charAt(0) == '\uFEFF') {
            trimmed = trimmed.substring(1).trim();
        }
        Object parsed = new JsonParser(trimmed).parseValue();
        int[] nodeCounter = new int[]{0};

        if (parsed instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> obj = (Map<String, Object>) parsed;
            int version = asInt(obj.get("schemaVersion"), CURRENT_SCHEMA_VERSION);
            if (version > CURRENT_SCHEMA_VERSION) {
                throw new RoadmapFormatException(
                        "Unsupported roadmap schema version " + version + ". Please update the app."
                );
            }
            String name = asString(obj.get("name"), "");
            String description = asString(obj.get("description"), "");

            Object nodesObj = obj.get("nodes");
            if (nodesObj == null) {
                nodesObj = obj.get("topics");
            }
            List<RoadmapNode> roots = new ArrayList<>();
            if (nodesObj instanceof List) {
                @SuppressWarnings("unchecked")
                List<Object> list = (List<Object>) nodesObj;
                for (int i = 0; i < list.size(); i++) {
                    RoadmapNode node = parseNode(list.get(i), 0, i, nodeCounter);
                    if (node != null) {
                        roots.add(node);
                    }
                }
            } else if (obj.containsKey("title")) {
                // Single-root object
                RoadmapNode single = parseNode(obj, 0, 0, nodeCounter);
                if (single != null) {
                    roots.add(single);
                }
            } else {
                throw new RoadmapFormatException("JSON must contain a \"nodes\" array.");
            }

            if (roots.isEmpty()) {
                throw new RoadmapFormatException("No valid topics were found in this roadmap.");
            }
            if (name.isEmpty()) {
                name = roots.get(0).title;
            }
            applyDefaultExpansion(roots, nodeCounter[0]);
            return new RoadmapNode.RoadmapDocument(version, name, description, roots);
        } else if (parsed instanceof List) {
            @SuppressWarnings("unchecked")
            List<Object> list = (List<Object>) parsed;
            List<RoadmapNode> roots = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                RoadmapNode node = parseNode(list.get(i), 0, i, nodeCounter);
                if (node != null) {
                    roots.add(node);
                }
            }
            if (roots.isEmpty()) {
                throw new RoadmapFormatException("No valid topics were found in this JSON array.");
            }
            applyDefaultExpansion(roots, nodeCounter[0]);
            return new RoadmapNode.RoadmapDocument(CURRENT_SCHEMA_VERSION, roots.get(0).title, "", roots);
        }

        throw new RoadmapFormatException("Expected a JSON object or array at the root.");
    }

    public static void markDuplicates(
            @NonNull RoadmapNode.RoadmapDocument doc,
            @NonNull List<Topic> existingTopics
    ) {
        Set<String> normalizedTitles = new HashSet<>();
        for (Topic topic : existingTopics) {
            if (topic.title != null) {
                String key = normalizeTitleKey(topic.title);
                if (!key.isEmpty()) {
                    normalizedTitles.add(key);
                }
            }
        }
        for (RoadmapNode root : doc.roots) {
            markDuplicatesRecursive(root, normalizedTitles);
        }
    }

    private static void markDuplicatesRecursive(@NonNull RoadmapNode node, @NonNull Set<String> existingKeys) {
        node.isDuplicate = existingKeys.contains(normalizeTitleKey(node.title));
        for (RoadmapNode child : node.children) {
            markDuplicatesRecursive(child, existingKeys);
        }
    }

    @NonNull
    public static String normalizeTitleKey(@Nullable String title) {
        if (title == null) return "";
        return title.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    @NonNull
    public static List<RoadmapNode> flattenVisible(@NonNull List<RoadmapNode> roots) {
        List<RoadmapNode> flat = new ArrayList<>();
        for (RoadmapNode root : roots) {
            flattenRecursive(root, flat);
        }
        return flat;
    }

    private static void flattenRecursive(@NonNull RoadmapNode node, @NonNull List<RoadmapNode> out) {
        out.add(node);
        if (node.expanded) {
            for (RoadmapNode child : node.children) {
                flattenRecursive(child, out);
            }
        }
    }

    public static void setSubtreeSelected(@NonNull RoadmapNode node, boolean selected) {
        node.selected = selected;
        for (RoadmapNode child : node.children) {
            setSubtreeSelected(child, selected);
        }
    }

    public static void setAllExpanded(@NonNull List<RoadmapNode> roots, boolean expanded) {
        for (RoadmapNode root : roots) {
            setSubtreeExpanded(root, expanded);
        }
    }

    private static void setSubtreeExpanded(@NonNull RoadmapNode node, boolean expanded) {
        node.expanded = expanded;
        for (RoadmapNode child : node.children) {
            setSubtreeExpanded(child, expanded);
        }
    }

    private static void applyDefaultExpansion(@NonNull List<RoadmapNode> roots, int totalNodes) {
        boolean collapseDeep = totalNodes > 25;
        for (RoadmapNode root : roots) {
            applyExpansionRecursive(root, collapseDeep);
        }
    }

    private static void applyExpansionRecursive(@NonNull RoadmapNode node, boolean collapseDeep) {
        node.expanded = !collapseDeep || node.depth == 0;
        for (RoadmapNode child : node.children) {
            applyExpansionRecursive(child, collapseDeep);
        }
    }

    @Nullable
    private static RoadmapNode parseNode(
            @Nullable Object raw,
            int depth,
            int fallbackOrder,
            @NonNull int[] counter
    ) throws RoadmapFormatException {
        if (!(raw instanceof Map)) {
            return null;
        }
        if (depth > MAX_DEPTH) {
            throw new RoadmapFormatException("Roadmap nesting exceeds maximum depth of " + MAX_DEPTH + ".");
        }
        if (counter[0] >= MAX_NODES) {
            throw new RoadmapFormatException("Roadmap exceeds maximum limit of " + MAX_NODES + " nodes.");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> map = (Map<String, Object>) raw;
        String title = asString(map.get("title"), "").trim();
        if (title.isEmpty()) {
            return null;
        }
        String description = asString(map.get("description"), "");
        String notes = asString(map.get("notes"), "");
        String resources = parseResources(map.get("resources"));
        String priority = asString(map.get("priority"), Topic.PRIORITY_NONE);
        int orderIndex = asInt(map.get("orderIndex"), fallbackOrder);

        RoadmapNode node = new RoadmapNode(title, description, notes, resources, priority, orderIndex);
        node.depth = depth;
        counter[0]++;

        Object childrenObj = map.get("children");
        if (childrenObj instanceof List) {
            @SuppressWarnings("unchecked")
            List<Object> list = (List<Object>) childrenObj;
            for (int i = 0; i < list.size(); i++) {
                RoadmapNode child = parseNode(list.get(i), depth + 1, i, counter);
                if (child != null) {
                    node.children.add(child);
                }
            }
        }
        return node;
    }

    @NonNull
    private static String parseResources(@Nullable Object raw) {
        if (raw == null) {
            return "";
        }
        if (raw instanceof String) {
            return ((String) raw).trim();
        }
        if (raw instanceof List) {
            @SuppressWarnings("unchecked")
            List<Object> list = (List<Object>) raw;
            StringBuilder sb = new StringBuilder();
            for (Object item : list) {
                String line = asString(item, "").trim();
                if (!line.isEmpty()) {
                    if (sb.length() > 0) sb.append('\n');
                    sb.append(line);
                }
            }
            return sb.toString();
        }
        return "";
    }

    @NonNull
    private static String asString(@Nullable Object raw, @NonNull String fallback) {
        if (raw == null) return fallback;
        if (raw instanceof String) return (String) raw;
        return String.valueOf(raw);
    }

    private static int asInt(@Nullable Object raw, int fallback) {
        if (raw instanceof Number) {
            return ((Number) raw).intValue();
        }
        if (raw instanceof String) {
            try {
                return Integer.parseInt(((String) raw).trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    public static final class RoadmapFormatException extends Exception {
        public RoadmapFormatException(@NonNull String message) {
            super(message);
        }
    }

    // Minimal RFC 8259 JSON parser (objects, arrays, strings, numbers, booleans, null)
    private static final class JsonParser {
        private final String input;
        private int pos = 0;

        JsonParser(@NonNull String input) {
            this.input = input;
        }

        Object parseValue() throws RoadmapFormatException {
            skipWhitespace();
            if (pos >= input.length()) {
                throw new RoadmapFormatException("Unexpected end of JSON input.");
            }
            char c = input.charAt(pos);
            if (c == '{') return parseObject();
            if (c == '[') return parseArray();
            if (c == '"') return parseString();
            if (c == 't') return parseLiteral("true", Boolean.TRUE);
            if (c == 'f') return parseLiteral("false", Boolean.FALSE);
            if (c == 'n') return parseLiteral("null", null);
            if (c == '-' || (c >= '0' && c <= '9')) return parseNumber();
            throw new RoadmapFormatException("Unexpected character '" + c + "' at position " + pos + ".");
        }

        private Map<String, Object> parseObject() throws RoadmapFormatException {
            pos++; // '{'
            Map<String, Object> map = new LinkedHashMap<>();
            skipWhitespace();
            if (pos < input.length() && input.charAt(pos) == '}') {
                pos++;
                return map;
            }
            while (true) {
                skipWhitespace();
                if (pos >= input.length() || input.charAt(pos) != '"') {
                    throw new RoadmapFormatException("Expected object key string at position " + pos + ".");
                }
                String key = parseString();
                skipWhitespace();
                if (pos >= input.length() || input.charAt(pos) != ':') {
                    throw new RoadmapFormatException("Expected ':' after key \"" + key + "\" at position " + pos + ".");
                }
                pos++;
                Object value = parseValue();
                map.put(key, value);
                skipWhitespace();
                if (pos >= input.length()) {
                    throw new RoadmapFormatException("Unterminated JSON object.");
                }
                char next = input.charAt(pos++);
                if (next == '}') return map;
                if (next != ',') {
                    throw new RoadmapFormatException("Expected ',' or '}' at position " + (pos - 1) + ".");
                }
            }
        }

        private List<Object> parseArray() throws RoadmapFormatException {
            pos++; // '['
            List<Object> list = new ArrayList<>();
            skipWhitespace();
            if (pos < input.length() && input.charAt(pos) == ']') {
                pos++;
                return list;
            }
            while (true) {
                list.add(parseValue());
                skipWhitespace();
                if (pos >= input.length()) {
                    throw new RoadmapFormatException("Unterminated JSON array.");
                }
                char next = input.charAt(pos++);
                if (next == ']') return list;
                if (next != ',') {
                    throw new RoadmapFormatException("Expected ',' or ']' at position " + (pos - 1) + ".");
                }
            }
        }

        private String parseString() throws RoadmapFormatException {
            pos++; // '"'
            StringBuilder sb = new StringBuilder();
            while (pos < input.length()) {
                char c = input.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c == '\\') {
                    if (pos >= input.length()) {
                        throw new RoadmapFormatException("Unterminated escape sequence.");
                    }
                    char esc = input.charAt(pos++);
                    switch (esc) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'b': sb.append('\b'); break;
                        case 'f': sb.append('\f'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            if (pos + 4 > input.length()) {
                                throw new RoadmapFormatException("Incomplete unicode escape at position " + pos + ".");
                            }
                            String hex = input.substring(pos, pos + 4);
                            try {
                                sb.append((char) Integer.parseInt(hex, 16));
                            } catch (NumberFormatException e) {
                                throw new RoadmapFormatException("Invalid unicode escape \\u" + hex + ".");
                            }
                            pos += 4;
                            break;
                        default:
                            throw new RoadmapFormatException("Invalid escape character '\\" + esc + "'.");
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new RoadmapFormatException("Unterminated JSON string.");
        }

        private Object parseLiteral(String literal, Object value) throws RoadmapFormatException {
            if (!input.startsWith(literal, pos)) {
                throw new RoadmapFormatException("Invalid token at position " + pos + ".");
            }
            pos += literal.length();
            return value;
        }

        private Number parseNumber() throws RoadmapFormatException {
            int start = pos;
            if (input.charAt(pos) == '-') pos++;
            while (pos < input.length() && Character.isDigit(input.charAt(pos))) pos++;
            boolean isFloat = false;
            if (pos < input.length() && input.charAt(pos) == '.') {
                isFloat = true;
                pos++;
                while (pos < input.length() && Character.isDigit(input.charAt(pos))) pos++;
            }
            if (pos < input.length() && (input.charAt(pos) == 'e' || input.charAt(pos) == 'E')) {
                isFloat = true;
                pos++;
                if (pos < input.length() && (input.charAt(pos) == '+' || input.charAt(pos) == '-')) pos++;
                while (pos < input.length() && Character.isDigit(input.charAt(pos))) pos++;
            }
            String token = input.substring(start, pos);
            try {
                if (isFloat) {
                    return Double.parseDouble(token);
                }
                long l = Long.parseLong(token);
                if (l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE) {
                    return (int) l;
                }
                return l;
            } catch (NumberFormatException e) {
                throw new RoadmapFormatException("Invalid number \"" + token + "\" at position " + start + ".");
            }
        }

        private void skipWhitespace() {
            while (pos < input.length()) {
                char c = input.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                    pos++;
                } else {
                    break;
                }
            }
        }
    }

    @NonNull
    public static String escapeJsonString(@Nullable String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format(Locale.US, "\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.toString();
    }

    @NonNull
    public static List<RoadmapNode> sortChildren(@NonNull List<RoadmapNode> nodes) {
        List<RoadmapNode> copy = new ArrayList<>(nodes);
        Collections.sort(copy, (a, b) -> Integer.compare(a.orderIndex, b.orderIndex));
        return copy;
    }
}

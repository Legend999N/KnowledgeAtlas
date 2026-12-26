package com.example.knowledgeatlas.utils;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;

import com.example.knowledgeatlas.models.Topic;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Exports a full atlas or single branch to shareable .atlas.json (schema v1) or Markdown (.md).
 */
public final class ExportUtils {

    public static final String EXPORTS_DIR_NAME = "exports";
    public static final String MIME_JSON = "application/json";
    public static final String MIME_MARKDOWN = "text/markdown";

    private ExportUtils() {}

    @NonNull
    public static String buildAtlasJson(
            @NonNull String name,
            @NonNull String description,
            @NonNull List<Topic> allTopics,
            @Nullable Integer rootTopicId
    ) {
        List<Topic> roots = resolveRoots(allTopics, rootTopicId);
        Map<Integer, List<Topic>> childrenMap = buildChildrenMap(allTopics);
        Set<Integer> visited = new HashSet<>();

        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"schemaVersion\": ").append(RoadmapJsonUtils.CURRENT_SCHEMA_VERSION).append(",\n");
        sb.append("  \"name\": \"").append(RoadmapJsonUtils.escapeJsonString(name)).append("\",\n");
        sb.append("  \"description\": \"").append(RoadmapJsonUtils.escapeJsonString(description)).append("\",\n");
        sb.append("  \"nodes\": [");
        if (!roots.isEmpty()) {
            sb.append('\n');
            int emitted = 0;
            for (Topic root : roots) {
                if (visited.contains(root.id)) continue;
                if (emitted > 0) sb.append(",\n");
                appendJsonNode(sb, root, childrenMap, visited, 2);
                emitted++;
            }
            sb.append('\n');
        }
        sb.append("  ]\n");
        sb.append("}\n");
        return sb.toString();
    }

    private static void appendJsonNode(
            @NonNull StringBuilder sb,
            @NonNull Topic topic,
            @NonNull Map<Integer, List<Topic>> childrenMap,
            @NonNull Set<Integer> visited,
            int indentLevel
    ) {
        visited.add(topic.id);
        String indent = repeatIndent(indentLevel);
        String fieldIndent = repeatIndent(indentLevel + 1);
        sb.append(indent).append("{\n");
        sb.append(fieldIndent).append("\"title\": \"").append(RoadmapJsonUtils.escapeJsonString(nonNull(topic.title))).append("\",\n");
        sb.append(fieldIndent).append("\"description\": \"").append(RoadmapJsonUtils.escapeJsonString(nonNull(topic.description))).append("\",\n");
        sb.append(fieldIndent).append("\"notes\": \"").append(RoadmapJsonUtils.escapeJsonString(nonNull(topic.notes))).append("\",\n");
        sb.append(fieldIndent).append("\"resources\": \"").append(RoadmapJsonUtils.escapeJsonString(nonNull(topic.resources))).append("\",\n");
        String priority = (topic.priority == null || topic.priority.isEmpty()) ? Topic.PRIORITY_NONE : topic.priority;
        sb.append(fieldIndent).append("\"priority\": \"").append(RoadmapJsonUtils.escapeJsonString(priority)).append("\",\n");
        sb.append(fieldIndent).append("\"orderIndex\": ").append(topic.orderIndex);

        List<Topic> children = childrenMap.get(topic.id);
        List<Topic> unvisitedChildren = new ArrayList<>();
        if (children != null) {
            for (Topic child : children) {
                if (!visited.contains(child.id)) {
                    unvisitedChildren.add(child);
                }
            }
        }
        if (!unvisitedChildren.isEmpty()) {
            sb.append(",\n").append(fieldIndent).append("\"children\": [\n");
            for (int i = 0; i < unvisitedChildren.size(); i++) {
                if (i > 0) sb.append(",\n");
                appendJsonNode(sb, unvisitedChildren.get(i), childrenMap, visited, indentLevel + 2);
            }
            sb.append('\n').append(fieldIndent).append("]\n");
        } else {
            sb.append('\n');
        }
        sb.append(indent).append("}");
    }

    @NonNull
    public static String buildMarkdown(
            @NonNull String title,
            @NonNull List<Topic> allTopics,
            @Nullable Integer rootTopicId
    ) {
        List<Topic> roots = resolveRoots(allTopics, rootTopicId);
        Map<Integer, List<Topic>> childrenMap = buildChildrenMap(allTopics);
        Set<Integer> visited = new HashSet<>();

        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(title).append("\n\n");
        if (roots.isEmpty()) {
            sb.append("_No topics to export._\n");
            return sb.toString();
        }
        for (Topic root : roots) {
            if (!visited.contains(root.id)) {
                appendMarkdownNode(sb, root, childrenMap, visited, 1);
            }
        }
        return sb.toString();
    }

    private static void appendMarkdownNode(
            @NonNull StringBuilder sb,
            @NonNull Topic topic,
            @NonNull Map<Integer, List<Topic>> childrenMap,
            @NonNull Set<Integer> visited,
            int depth
    ) {
        visited.add(topic.id);
        int pct = topic.isCompleted ? 100 : Math.max(0, Math.min(100, topic.progress));
        String statusBadge = topic.isCompleted ? "[x]" : "[ ]";
        String prioritySuffix = formatPriorityBadge(topic.priority);

        if (depth <= 4) {
            String hashes = repeat('#', depth + 1);
            sb.append(hashes).append(' ').append(nonNull(topic.title));
            if (!prioritySuffix.isEmpty()) {
                sb.append(" (").append(prioritySuffix).append(')');
            }
            sb.append(" — ").append(pct).append("%\n\n");
        } else {
            String indent = repeat(' ', Math.max(0, (depth - 5) * 2));
            sb.append(indent).append("- ").append(statusBadge).append(' ').append(nonNull(topic.title));
            if (!prioritySuffix.isEmpty()) {
                sb.append(" _(").append(prioritySuffix).append(")_");
            }
            sb.append(" — ").append(pct).append("%\n");
        }

        String desc = nonNull(topic.description).trim();
        if (!desc.isEmpty()) {
            sb.append(desc).append("\n\n");
        }
        String notes = nonNull(topic.notes).trim();
        if (!notes.isEmpty()) {
            sb.append("**Notes:**\n").append(notes).append("\n\n");
        }
        String res = nonNull(topic.resources).trim();
        if (!res.isEmpty()) {
            sb.append("**Resources:**\n");
            for (String line : res.split("\\r?\\n")) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty()) {
                    sb.append("- ").append(trimmed).append('\n');
                }
            }
            sb.append('\n');
        }

        List<Topic> children = childrenMap.get(topic.id);
        if (children != null) {
            for (Topic child : children) {
                if (!visited.contains(child.id)) {
                    appendMarkdownNode(sb, child, childrenMap, visited, depth + 1);
                }
            }
        }
    }

    @NonNull
    public static String sanitizeExportBaseName(@Nullable String raw) {
        if (raw == null) return "knowledge_atlas";
        String slug = raw.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        if (slug.isEmpty()) return "knowledge_atlas";
        return slug.length() > 48 ? slug.substring(0, 48) : slug;
    }

    public static void writeTextToUri(@NonNull Context context, @NonNull Uri uri, @NonNull String content)
            throws IOException {
        try (OutputStream os = context.getContentResolver().openOutputStream(uri, "wt")) {
            if (os == null) {
                throw new IOException("Unable to open destination file.");
            }
            os.write(content.getBytes(StandardCharsets.UTF_8));
            os.flush();
        }
    }

    @NonNull
    public static File writeExportFileForSharing(
            @NonNull Context context,
            @NonNull String fileName,
            @NonNull String content
    ) throws IOException {
        File dir = new File(context.getFilesDir(), EXPORTS_DIR_NAME);
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Could not create exports directory.");
        }
        String safeName = AttachmentUtils.sanitizeFileName(fileName);
        File target = new File(dir, safeName);
        if (!AttachmentUtils.isInsideDirectory(target, dir)) {
            throw new SecurityException("Invalid export file path.");
        }
        try (FileOutputStream fos = new FileOutputStream(target)) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
            fos.flush();
        }
        return target;
    }

    public static void shareExport(
            @NonNull Context context,
            @NonNull String chooserTitle,
            @NonNull String fileName,
            @NonNull String mimeType,
            @NonNull String content
    ) {
        try {
            File file = writeExportFileForSharing(context, fileName, content);
            Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", file);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType(mimeType);
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.putExtra(Intent.EXTRA_SUBJECT, chooserTitle);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            context.startActivity(Intent.createChooser(intent, chooserTitle));
        } catch (Exception e) {
            Toast.makeText(context, "Could not share export: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @NonNull
    private static List<Topic> resolveRoots(@NonNull List<Topic> allTopics, @Nullable Integer rootTopicId) {
        List<Topic> roots = new ArrayList<>();
        if (rootTopicId != null) {
            for (Topic t : allTopics) {
                if (t.id == rootTopicId) {
                    roots.add(t);
                    break;
                }
            }
            return roots;
        }
        Set<Integer> allIds = new HashSet<>();
        for (Topic t : allTopics) {
            allIds.add(t.id);
        }
        for (Topic t : allTopics) {
            if (t.parentTopicId == null || !allIds.contains(t.parentTopicId)) {
                roots.add(t);
            }
        }
        sortTopics(roots);
        return roots;
    }

    @NonNull
    private static Map<Integer, List<Topic>> buildChildrenMap(@NonNull List<Topic> allTopics) {
        Map<Integer, List<Topic>> map = new HashMap<>();
        for (Topic t : allTopics) {
            if (t.parentTopicId != null) {
                List<Topic> children = map.get(t.parentTopicId);
                if (children == null) {
                    children = new ArrayList<>();
                    map.put(t.parentTopicId, children);
                }
                children.add(t);
            }
        }
        for (List<Topic> list : map.values()) {
            sortTopics(list);
        }
        return map;
    }

    private static void sortTopics(@NonNull List<Topic> list) {
        Collections.sort(list, (a, b) -> {
            int cmp = Integer.compare(a.orderIndex, b.orderIndex);
            return cmp != 0 ? cmp : Integer.compare(a.id, b.id);
        });
    }

    @NonNull
    private static String formatPriorityBadge(@Nullable String priority) {
        if (Topic.PRIORITY_RECOMMENDED.equals(priority)) return "Recommended";
        if (Topic.PRIORITY_ALTERNATIVE.equals(priority)) return "Alternative";
        if (Topic.PRIORITY_OPTIONAL.equals(priority)) return "Optional";
        return "";
    }

    @NonNull
    private static String nonNull(@Nullable String s) {
        return s != null ? s : "";
    }

    @NonNull
    private static String repeatIndent(int levels) {
        StringBuilder sb = new StringBuilder(levels * 2);
        for (int i = 0; i < levels; i++) {
            sb.append("  ");
        }
        return sb.toString();
    }

    @NonNull
    private static String repeat(char c, int count) {
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            sb.append(c);
        }
        return sb.toString();
    }
}

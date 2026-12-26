package com.example.knowledgeatlas.models;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

public class RoadmapNode {
    public String title;
    public String description;
    public String notes;
    public String resources;
    public String priority; // Topic.PRIORITY_*
    public int orderIndex;
    public final List<RoadmapNode> children = new ArrayList<>();

    // Preview UI state (not persisted directly)
    public boolean selected = true;
    public boolean expanded = true;
    public boolean isDuplicate = false;
    public int depth = 0;

    public RoadmapNode(
            @NonNull String title,
            @Nullable String description,
            @Nullable String notes,
            @Nullable String resources,
            @Nullable String priority,
            int orderIndex
    ) {
        this.title = title;
        this.description = description != null ? description : "";
        this.notes = notes != null ? notes : "";
        this.resources = resources != null ? resources : "";
        this.priority = normalizePriority(priority);
        this.orderIndex = orderIndex;
    }

    @NonNull
    public static String normalizePriority(@Nullable String raw) {
        if (raw == null) {
            return Topic.PRIORITY_NONE;
        }
        String lower = raw.trim().toLowerCase(java.util.Locale.ROOT);
        switch (lower) {
            case Topic.PRIORITY_RECOMMENDED:
                return Topic.PRIORITY_RECOMMENDED;
            case Topic.PRIORITY_ALTERNATIVE:
                return Topic.PRIORITY_ALTERNATIVE;
            case Topic.PRIORITY_OPTIONAL:
                return Topic.PRIORITY_OPTIONAL;
            default:
                return Topic.PRIORITY_NONE;
        }
    }

    public static final class RoadmapDocument {
        public final int schemaVersion;
        public final String name;
        public final String description;
        public final List<RoadmapNode> roots;

        public RoadmapDocument(
                int schemaVersion,
                @NonNull String name,
                @NonNull String description,
                @NonNull List<RoadmapNode> roots
        ) {
            this.schemaVersion = schemaVersion;
            this.name = name;
            this.description = description;
            this.roots = roots;
        }

        public int countTotalNodes() {
            int total = 0;
            for (RoadmapNode root : roots) {
                total += countSubtree(root);
            }
            return total;
        }

        public int countSelectedNodes() {
            int total = 0;
            for (RoadmapNode root : roots) {
                total += countSelectedSubtree(root);
            }
            return total;
        }

        public int countDuplicateNodes() {
            int total = 0;
            for (RoadmapNode root : roots) {
                total += countDuplicateSubtree(root);
            }
            return total;
        }

        private static int countSubtree(@NonNull RoadmapNode node) {
            int total = 1;
            for (RoadmapNode child : node.children) {
                total += countSubtree(child);
            }
            return total;
        }

        private static int countSelectedSubtree(@NonNull RoadmapNode node) {
            int total = node.selected ? 1 : 0;
            for (RoadmapNode child : node.children) {
                total += countSelectedSubtree(child);
            }
            return total;
        }

        private static int countDuplicateSubtree(@NonNull RoadmapNode node) {
            int total = node.isDuplicate ? 1 : 0;
            for (RoadmapNode child : node.children) {
                total += countDuplicateSubtree(child);
            }
            return total;
        }
    }
}

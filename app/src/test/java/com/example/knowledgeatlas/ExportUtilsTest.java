package com.example.knowledgeatlas;

import com.example.knowledgeatlas.models.RoadmapNode;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.ExportUtils;
import com.example.knowledgeatlas.utils.RoadmapJsonUtils;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ExportUtilsTest {

    private List<Topic> buildSampleTopics() {
        Topic root = new Topic("Backend", "Server fundamentals", "- [ ] Learn HTTP", "https://roadmap.sh/backend", 1, null, "u1");
        root.id = 1;
        root.priority = Topic.PRIORITY_RECOMMENDED;
        root.orderIndex = 0;
        root.progress = 50;

        Topic childA = new Topic("APIs", "REST & GraphQL", "Handle \"quotes\" safely", "", 1, 1, "u1");
        childA.id = 2;
        childA.priority = Topic.PRIORITY_RECOMMENDED;
        childA.orderIndex = 1;
        childA.progress = 100;
        childA.isCompleted = true;

        Topic childB = new Topic("Internet", "DNS & TCP", "", "https://example.com", 1, 1, "u1");
        childB.id = 3;
        childB.priority = Topic.PRIORITY_OPTIONAL;
        childB.orderIndex = 0;

        Topic otherRoot = new Topic("DSA", "Algorithms", "", "", 1, null, "u1");
        otherRoot.id = 4;
        otherRoot.orderIndex = 1;

        return Arrays.asList(root, childA, childB, otherRoot);
    }

    @Test
    public void buildAtlasJson_roundTripsThroughRoadmapParserInOrder() throws Exception {
        String json = ExportUtils.buildAtlasJson("My Atlas", "Backup", buildSampleTopics(), null);
        RoadmapNode.RoadmapDocument parsed = RoadmapJsonUtils.parseRoadmap(json);

        assertEquals("My Atlas", parsed.name);
        assertEquals(2, parsed.roots.size());
        assertEquals("Backend", parsed.roots.get(0).title);
        assertEquals("Internet", parsed.roots.get(0).children.get(0).title);
        assertEquals("APIs", parsed.roots.get(0).children.get(1).title);
        assertEquals("Handle \"quotes\" safely", parsed.roots.get(0).children.get(1).notes);
        assertEquals(Topic.PRIORITY_OPTIONAL, parsed.roots.get(0).children.get(0).priority);
    }

    @Test
    public void buildAtlasJson_singleBranchExcludesOtherRoots() throws Exception {
        String json = ExportUtils.buildAtlasJson("Backend", "", buildSampleTopics(), 1);
        RoadmapNode.RoadmapDocument parsed = RoadmapJsonUtils.parseRoadmap(json);
        assertEquals(1, parsed.roots.size());
        assertEquals(3, parsed.countTotalNodes());
        assertFalse(json.contains("\"DSA\""));
    }

    @Test
    public void buildMarkdown_includesHeadingsProgressAndNotes() {
        String md = ExportUtils.buildMarkdown("My Atlas", buildSampleTopics(), null);
        assertTrue(md.contains("# My Atlas"));
        assertTrue(md.contains("## Backend (Recommended) — 50%"));
        assertTrue(md.contains("### Internet (Optional) — 0%"));
        assertTrue(md.contains("- [ ] Learn HTTP"));
        assertTrue(md.contains("- https://roadmap.sh/backend"));
    }

    @Test
    public void sanitizeExportBaseName_createsSafeSlug() {
        assertEquals("backend_developer_2026", ExportUtils.sanitizeExportBaseName("Backend Developer (2026)!"));
        assertEquals("knowledge_atlas", ExportUtils.sanitizeExportBaseName("   !!!  "));
    }
}

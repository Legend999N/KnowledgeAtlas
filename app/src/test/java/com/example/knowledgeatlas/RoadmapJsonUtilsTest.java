package com.example.knowledgeatlas;

import com.example.knowledgeatlas.models.RoadmapNode;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.RoadmapJsonUtils;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RoadmapJsonUtilsTest {

    @Test
    public void parseRoadmap_readsNestedTreeAndPriorities() throws Exception {
        String json = "\uFEFF{"
                + "\"schemaVersion\": 1,"
                + "\"name\": \"Backend\","
                + "\"description\": \"Starter backend path\","
                + "\"nodes\": ["
                + "  {"
                + "    \"title\": \"Internet\","
                + "    \"notes\": \"- [ ] HTTP\\n- [ ] DNS\","
                + "    \"resources\": [\"https://example.com/a\", \"https://example.com/b\"],"
                + "    \"priority\": \"RECOMMENDED\","
                + "    \"children\": ["
                + "      {\"title\": \"Go\", \"priority\": \"alternative\"},"
                + "      {\"title\": \"Rust\", \"priority\": \"optional\"},"
                + "      {\"title\": \"Unknown\", \"priority\": \"bogus\"}"
                + "    ]"
                + "  }"
                + "]}";

        RoadmapNode.RoadmapDocument doc = RoadmapJsonUtils.parseRoadmap(json);
        assertEquals("Backend", doc.name);
        assertEquals(4, doc.countTotalNodes());
        RoadmapNode root = doc.roots.get(0);
        assertEquals(Topic.PRIORITY_RECOMMENDED, root.priority);
        assertEquals("- [ ] HTTP\n- [ ] DNS", root.notes);
        assertEquals("https://example.com/a\nhttps://example.com/b", root.resources);
        assertEquals(Topic.PRIORITY_ALTERNATIVE, root.children.get(0).priority);
        assertEquals(Topic.PRIORITY_OPTIONAL, root.children.get(1).priority);
        assertEquals(Topic.PRIORITY_NONE, root.children.get(2).priority);
        assertEquals(1, root.children.get(0).depth);
    }

    @Test
    public void markDuplicates_matchesCaseAndWhitespaceInsensitively() throws Exception {
        String json = "{\"nodes\": [{\"title\": \"  Relational   Databases \", \"children\": [{\"title\": \"SQLite\"}]}]}";
        RoadmapNode.RoadmapDocument doc = RoadmapJsonUtils.parseRoadmap(json);
        Topic existing = new Topic("relational databases", "", "", "", 1, null, "u1");
        RoadmapJsonUtils.markDuplicates(doc, Collections.singletonList(existing));
        assertTrue(doc.roots.get(0).isDuplicate);
        assertFalse(doc.roots.get(0).children.get(0).isDuplicate);
        assertEquals(1, doc.countDuplicateNodes());
    }

    @Test
    public void flattenVisible_respectsExpandedStateAndSelectionCascade() throws Exception {
        String json = "{\"nodes\": [{\"title\": \"Root\", \"children\": [{\"title\": \"Child 1\"}, {\"title\": \"Child 2\"}]}]}";
        RoadmapNode.RoadmapDocument doc = RoadmapJsonUtils.parseRoadmap(json);
        RoadmapNode root = doc.roots.get(0);
        assertEquals(3, RoadmapJsonUtils.flattenVisible(doc.roots).size());

        root.expanded = false;
        List<RoadmapNode> collapsed = RoadmapJsonUtils.flattenVisible(doc.roots);
        assertEquals(1, collapsed.size());

        RoadmapJsonUtils.setSubtreeSelected(root, false);
        assertEquals(0, doc.countSelectedNodes());
    }

    @Test(expected = RoadmapJsonUtils.RoadmapFormatException.class)
    public void parseRoadmap_rejectsFutureSchemaVersion() throws Exception {
        RoadmapJsonUtils.parseRoadmap("{\"schemaVersion\": 99, \"nodes\": [{\"title\": \"X\"}]}");
    }

    @Test(expected = RoadmapJsonUtils.RoadmapFormatException.class)
    public void parseRoadmap_rejectsInvalidJson() throws Exception {
        RoadmapJsonUtils.parseRoadmap("{not valid");
    }

    @Test
    public void escapeJsonString_escapesControlCharactersAndQuotes() {
        assertEquals("hello \\\"world\\\"\\n\\t\\\\", RoadmapJsonUtils.escapeJsonString("hello \"world\"\n\t\\"));
    }
}

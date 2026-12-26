package com.example.knowledgeatlas;

import com.example.knowledgeatlas.utils.NotesMarkdownUtils;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class NotesMarkdownUtilsTest {

    @Test
    public void parseNotes_handlesHeadingsChecklistsBulletsAndCodeBlocks() {
        String raw = "# Overview\n"
                + "- [ ] Read HTTP docs\n"
                + "- [x] Try curl\n"
                + "* Remember status codes\n"
                + "```\n"
                + "GET /api/topics HTTP/1.1\n"
                + "```\n"
                + "Done!";

        List<NotesMarkdownUtils.NoteBlock> blocks = NotesMarkdownUtils.parseNotes(raw);
        assertEquals(6, blocks.size());
        assertEquals(NotesMarkdownUtils.NoteBlock.Type.HEADING, blocks.get(0).type);
        assertEquals(1, blocks.get(0).level);
        assertEquals("Overview", blocks.get(0).text);

        assertEquals(NotesMarkdownUtils.NoteBlock.Type.CHECKLIST, blocks.get(1).type);
        assertFalse(blocks.get(1).checked);
        assertEquals(1, blocks.get(1).lineIndex);

        assertEquals(NotesMarkdownUtils.NoteBlock.Type.CHECKLIST, blocks.get(2).type);
        assertTrue(blocks.get(2).checked);

        assertEquals(NotesMarkdownUtils.NoteBlock.Type.BULLET, blocks.get(3).type);
        assertEquals(NotesMarkdownUtils.NoteBlock.Type.CODE_BLOCK, blocks.get(4).type);
        assertEquals("GET /api/topics HTTP/1.1", blocks.get(4).text);
        assertEquals(NotesMarkdownUtils.NoteBlock.Type.PARAGRAPH, blocks.get(5).type);
    }

    @Test
    public void toggleChecklistItem_updatesOnlyTargetLineAndPreservesCrlf() {
        String raw = "- [ ] First\r\n- [x] Second\r\nPlain line";
        String checkedFirst = NotesMarkdownUtils.toggleChecklistItem(raw, 0, true);
        assertEquals("- [x] First\r\n- [x] Second\r\nPlain line", checkedFirst);

        String uncheckedSecond = NotesMarkdownUtils.toggleChecklistItem(checkedFirst, 1, false);
        assertEquals("- [x] First\r\n- [ ] Second\r\nPlain line", uncheckedSecond);
    }

    @Test
    public void parseResources_extractsMarkdownLabeledAndBareUrls() {
        String raw = "[MDN HTTP Guide](https://developer.mozilla.org/en-US/docs/Web/HTTP)\n"
                + "Roadmap: https://roadmap.sh/backend.\n"
                + "https://example.com/intro-guide\n"
                + "Read chapter 3 offline";

        NotesMarkdownUtils.ParsedResources parsed = NotesMarkdownUtils.parseResources(raw);
        assertEquals(3, parsed.links.size());
        assertEquals("MDN HTTP Guide", parsed.links.get(0).title);
        assertEquals("DEVELOPER.MOZILLA.ORG", parsed.links.get(0).domain);
        assertEquals("Roadmap", parsed.links.get(1).title);
        assertEquals("https://roadmap.sh/backend", parsed.links.get(1).url);
        assertEquals("Intro guide", parsed.links.get(2).title);
        assertEquals(1, parsed.extraLines.size());
        assertEquals("Read chapter 3 offline", parsed.extraLines.get(0));
    }
}

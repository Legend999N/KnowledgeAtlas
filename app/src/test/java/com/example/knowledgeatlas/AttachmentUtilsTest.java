package com.example.knowledgeatlas;

import com.example.knowledgeatlas.utils.AttachmentUtils;

import org.junit.Test;

import java.io.File;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AttachmentUtilsTest {

    @Test
    public void sanitizeFileName_stripsTraversalAndUnsafeChars() {
        assertEquals("evil.pdf", AttachmentUtils.sanitizeFileName("../../etc/evil.pdf"));
        assertEquals("note_a_b.png", AttachmentUtils.sanitizeFileName("C:\\dir\\note|a?b.png"));
        assertEquals("attachment", AttachmentUtils.sanitizeFileName("   "));
        assertEquals("attachment", AttachmentUtils.sanitizeFileName(null));
        assertFalse(AttachmentUtils.sanitizeFileName("..secret..pdf").contains(".."));
    }

    @Test
    public void sanitizeFileName_capsLongBaseNameAndKeepsExtension() {
        StringBuilder longBase = new StringBuilder();
        for (int i = 0; i < 120; i++) {
            longBase.append('a');
        }
        String result = AttachmentUtils.sanitizeFileName(longBase + ".pdf");
        assertTrue(result.endsWith(".pdf"));
        assertEquals(84, result.length());
    }

    @Test
    public void getDisplayName_stripsUuidPrefixOnly() {
        File prefixed = new File("/tmp/550e8400-e29b-41d4-a716-446655440000_notes.pdf");
        assertEquals("notes.pdf", AttachmentUtils.getDisplayName(prefixed));

        File regular = new File("/tmp/notes.pdf");
        assertEquals("notes.pdf", AttachmentUtils.getDisplayName(regular));
    }

    @Test
    public void getUserInitials_handlesNameEmailAndBlank() {
        assertEquals("XK", AttachmentUtils.getUserInitials("Xavior Kane", "x@example.com"));
        assertEquals("N", AttachmentUtils.getUserInitials("Nishchay", "n@example.com"));
        assertEquals("XE", AttachmentUtils.getUserInitials("", "xavior.e@example.com"));
        assertEquals("KA", AttachmentUtils.getUserInitials(null, null));
    }
}

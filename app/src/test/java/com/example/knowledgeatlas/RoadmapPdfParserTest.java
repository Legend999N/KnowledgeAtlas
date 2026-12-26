package com.example.knowledgeatlas;

import com.example.knowledgeatlas.models.RoadmapNode;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.RoadmapJsonUtils;
import com.example.knowledgeatlas.utils.RoadmapPdfParser;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.Deflater;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RoadmapPdfParserTest {

    @Test
    public void isPdfBytes_checksMagicHeader() {
        assertTrue(RoadmapPdfParser.isPdfBytes("%PDF-1.4\n".getBytes(StandardCharsets.ISO_8859_1)));
        assertFalse(RoadmapPdfParser.isPdfBytes("{\"nodes\":[]}".getBytes(StandardCharsets.UTF_8)));
        assertFalse(RoadmapPdfParser.isPdfBytes(null));
    }

    @Test
    public void parsePdf_extractsRoadmapShBoxesPrioritiesAndConnectors() throws Exception {
        String cmap = "/CIDInit /ProcSet findresource begin\n"
                + "begincmap\n"
                + "11 beginbfchar\n"
                + "<0001> <0042>\n" // B
                + "<0002> <0061>\n" // a
                + "<0003> <0063>\n" // c
                + "<0004> <006B>\n" // k
                + "<0005> <0041>\n" // A
                + "<0006> <0050>\n" // P
                + "<0007> <0049>\n" // I
                + "<0008> <0052>\n" // R
                + "<0009> <0045>\n" // E
                + "<000A> <0053>\n" // S
                + "<000B> <0054>\n" // T
                + "endbfchar\n"
                + "endcmap\n";

        // Page height 800; top-down y = 800 - pdfY
        String content = "q\n"
                // Legend chrome to ignore
                + "1 1 1 rg 20 700 180 80 re f\n"
                + "BT /F7 12 Tf 1 0 0 1 30 740 Tm (Personal Recommendation) Tj ET\n"
                // Root title ("Back")
                + "BT /F7 24 Tf 1 0 0 1 250 650 Tm <0001000200030004> Tj ET\n"
                // Yellow main box ("API") at y=500..530 (top-down 270..300)
                + "0.99 1 0 rg 200 500 120 30 re f\n"
                + "BT /F7 14 Tf 1 0 0 1 230 510 Tm <000500060007> Tj ET\n"
                // Blue connector linking API box to REST box
                + "0.17 0.47 0.89 rg 320 510 60 12 re f\n"
                // Cream subtopic box ("REST") at x=380..480, y=500..530 + purple priority badge
                + "1 0.9 0.6 rg 380 500 100 30 re f\n"
                + "0.53 0.31 1 rg 468 518 10 10 re f\n"
                + "BT /F7 14 Tf 1 0 0 1 400 510 Tm <00080009000A000B> Tj ET\n"
                // Cream subtopic box ("SOAP") with green alternative badge
                + "1 0.9 0.6 rg 380 450 100 30 re f\n"
                + "0.31 0.48 0.16 rg 468 468 10 10 re f\n"
                + "BT /F7 14 Tf 1 0 0 1 400 460 Tm (SOAP) Tj ET\n"
                // Cream subtopic box ("RPC") with grey optional badge
                + "1 0.9 0.6 rg 380 400 100 30 re f\n"
                + "0.57 0.57 0.57 rg 468 418 10 10 re f\n"
                + "BT /F7 14 Tf 1 0 0 1 400 410 Tm (RPC) Tj ET\n"
                + "Q\n";

        byte[] pdf = buildSyntheticPdf("Backend Roadmap: Test", content, cmap);
        RoadmapNode.RoadmapDocument doc = RoadmapPdfParser.parsePdf(pdf, "sample.pdf");

        assertEquals("Back", doc.name);
        assertEquals(1, doc.roots.size());
        RoadmapNode root = doc.roots.get(0);
        assertEquals(1, root.children.size());

        RoadmapNode api = root.children.get(0);
        assertEquals("API", api.title);
        assertEquals(3, api.children.size());
        assertEquals("REST", api.children.get(0).title);
        assertEquals(Topic.PRIORITY_RECOMMENDED, api.children.get(0).priority);
        assertEquals("SOAP", api.children.get(1).title);
        assertEquals(Topic.PRIORITY_ALTERNATIVE, api.children.get(1).priority);
        assertEquals("RPC", api.children.get(2).title);
        assertEquals(Topic.PRIORITY_OPTIONAL, api.children.get(2).priority);
    }

    @Test
    public void parsePdf_fallsBackToHeadingHierarchyForTextOnlyPdf() throws Exception {
        String content = "BT /F7 20 Tf 1 0 0 1 40 720 Tm (Data Engineering) Tj ET\n"
                + "BT /F7 16 Tf 1 0 0 1 40 660 Tm (Storage) Tj ET\n"
                + "BT /F7 12 Tf 1 0 0 1 60 630 Tm (Data Lakes) Tj ET\n"
                + "BT /F7 12 Tf 1 0 0 1 60 605 Tm (Warehouses) Tj ET\n";

        byte[] pdf = buildSyntheticPdf("Data Engineering", content, null);
        RoadmapNode.RoadmapDocument doc = RoadmapPdfParser.parsePdf(pdf, "data.pdf");
        assertEquals("Data Engineering", doc.name);
        assertEquals(1, doc.roots.get(0).children.size());
        assertEquals("Storage", doc.roots.get(0).children.get(0).title);
        assertEquals(2, doc.roots.get(0).children.get(0).children.size());
    }

    @Test(expected = RoadmapJsonUtils.RoadmapFormatException.class)
    public void parsePdf_rejectsImageOnlyPdfWithoutText() throws Exception {
        byte[] pdf = buildSyntheticPdf("Empty", "q 1 0 0 rg 10 10 50 50 re f Q\n", null);
        RoadmapPdfParser.parsePdf(pdf, "scan.pdf");
    }

    private static byte[] buildSyntheticPdf(String title, String contentStream, String toUnicodeCmap) throws IOException {
        byte[] compressedContent = deflate(contentStream.getBytes(StandardCharsets.ISO_8859_1));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeAscii(out, "%PDF-1.4\n");
        writeAscii(out, "1 0 obj\n<</Title (" + title + ")>>\nendobj\n");
        if (toUnicodeCmap != null) {
            byte[] compressedCmap = deflate(toUnicodeCmap.getBytes(StandardCharsets.ISO_8859_1));
            writeAscii(out, "2 0 obj\n<</Type /Page /MediaBox [0 0 600 800] /Resources <</Font <</F7 4 0 R>>>> /Contents 3 0 R>>\nendobj\n");
            writeAscii(out, "3 0 obj\n<</Filter /FlateDecode /Length " + compressedContent.length + ">>\nstream\n");
            out.write(compressedContent);
            writeAscii(out, "\nendstream\nendobj\n");
            writeAscii(out, "4 0 obj\n<</Type /Font /ToUnicode 5 0 R>>\nendobj\n");
            writeAscii(out, "5 0 obj\n<</Filter /FlateDecode /Length " + compressedCmap.length + ">>\nstream\n");
            out.write(compressedCmap);
            writeAscii(out, "\nendstream\nendobj\n");
        } else {
            writeAscii(out, "2 0 obj\n<</Type /Page /MediaBox [0 0 600 800] /Contents 3 0 R>>\nendobj\n");
            writeAscii(out, "3 0 obj\n<</Filter /FlateDecode /Length " + compressedContent.length + ">>\nstream\n");
            out.write(compressedContent);
            writeAscii(out, "\nendstream\nendobj\n");
        }
        writeAscii(out, "%%EOF\n");
        return out.toByteArray();
    }

    private static byte[] deflate(byte[] input) throws IOException {
        Deflater deflater = new Deflater();
        deflater.setInput(input);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[1024];
        while (!deflater.finished()) {
            int n = deflater.deflate(buf);
            out.write(buf, 0, n);
        }
        deflater.end();
        return out.toByteArray();
    }

    private static void writeAscii(ByteArrayOutputStream out, String s) throws IOException {
        out.write(s.getBytes(StandardCharsets.ISO_8859_1));
    }
}

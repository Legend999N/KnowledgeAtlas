package com.example.knowledgeatlas.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.knowledgeatlas.models.RoadmapNode;
import com.example.knowledgeatlas.models.Topic;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Pure Java, offline, on-device converter for vector roadmap.sh PDFs (and general text PDFs).
 * Extracts ToUnicode CMaps, decoded text positions, filled box colors (main yellow sections,
 * cream subtopics, indigo link boxes), priority badges (purple/green/grey), white group
 * containers, and blue connector paths into a {@link RoadmapNode.RoadmapDocument}.
 */
public final class RoadmapPdfParser {

    private static final int MAX_DECOMPRESSED_STREAM_BYTES = 16 * 1024 * 1024;
    private static final int MAX_TOTAL_DECOMPRESSED_BYTES = 32 * 1024 * 1024;

    private static final Pattern OBJ_PATTERN = Pattern.compile("(\\d+)\\s+\\d+\\s+obj\\b(.*?)endobj", Pattern.DOTALL);
    private static final Pattern TITLE_META_PATTERN = Pattern.compile("/Title\\s*\\(([^)]{1,200})\\)");
    private static final Pattern MEDIABOX_PATTERN = Pattern.compile("/MediaBox\\s*\\[\\s*([0-9.-]+)\\s+([0-9.-]+)\\s+([0-9.-]+)\\s+([0-9.-]+)\\s*]");
    private static final Pattern FONT_REF_PATTERN = Pattern.compile("/([A-Za-z0-9_+.-]+)\\s+(\\d+)\\s+\\d+\\s+R");
    private static final Pattern TO_UNICODE_PATTERN = Pattern.compile("/ToUnicode\\s+(\\d+)\\s+\\d+\\s+R");
    private static final Pattern CONTENTS_SINGLE_PATTERN = Pattern.compile("/Contents\\s+(\\d+)\\s+\\d+\\s+R");
    private static final Pattern CONTENTS_ARRAY_PATTERN = Pattern.compile("/Contents\\s*\\[([^]]+)]");
    private static final Pattern REF_PATTERN = Pattern.compile("(\\d+)\\s+\\d+\\s+R");
    private static final Pattern BFCHAR_BLOCK = Pattern.compile("beginbfchar(.*?)endbfchar", Pattern.DOTALL);
    private static final Pattern BFCHAR_PAIR = Pattern.compile("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>");
    private static final Pattern BFRANGE_BLOCK = Pattern.compile("beginbfrange(.*?)endbfrange", Pattern.DOTALL);
    private static final Pattern BFRANGE_TRIPLE = Pattern.compile("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>");
    private static final Pattern BFRANGE_ARRAY = Pattern.compile("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*\\[([^]]+)]");
    private static final Pattern HEX_TOKEN = Pattern.compile("<([0-9A-Fa-f]+)>");

    private RoadmapPdfParser() {}

    public static boolean isPdfBytes(@Nullable byte[] data) {
        if (data == null || data.length < 5) {
            return false;
        }
        return data[0] == '%' && data[1] == 'P' && data[2] == 'D' && data[3] == 'F' && data[4] == '-';
    }

    @NonNull
    public static RoadmapNode.RoadmapDocument parsePdf(
            @NonNull byte[] pdfBytes,
            @Nullable String fallbackName
    ) throws RoadmapJsonUtils.RoadmapFormatException {
        if (!isPdfBytes(pdfBytes)) {
            throw new RoadmapJsonUtils.RoadmapFormatException("Selected file is not a valid PDF document.");
        }

        String latin = new String(pdfBytes, StandardCharsets.ISO_8859_1);
        Map<Integer, int[]> objBounds = indexObjects(latin);
        if (objBounds.isEmpty()) {
            throw new RoadmapJsonUtils.RoadmapFormatException("Could not read PDF object structure.");
        }

        String metaTitle = extractMetadataTitle(latin);
        Map<Integer, Map<Integer, String>> cmapCache = new HashMap<>();
        int[] totalDecompressed = new int[]{0};

        // Find page objects; fall back to scanning any object with /Contents if /Type /Page missing
        List<Integer> pageObjIds = new ArrayList<>();
        for (Map.Entry<Integer, int[]> entry : objBounds.entrySet()) {
            String body = slice(latin, entry.getValue());
            if (body.contains("/Type /Page") && !body.contains("/Type /Pages")) {
                pageObjIds.add(entry.getKey());
            }
        }
        Collections.sort(pageObjIds);
        if (pageObjIds.isEmpty()) {
            for (Map.Entry<Integer, int[]> entry : objBounds.entrySet()) {
                String body = slice(latin, entry.getValue());
                if (body.contains("/Contents")) {
                    pageObjIds.add(entry.getKey());
                }
            }
            Collections.sort(pageObjIds);
        }

        List<TextItem> allTexts = new ArrayList<>();
        List<ShapeRect> allRects = new ArrayList<>();
        List<StrokeSeg> allStrokes = new ArrayList<>();
        float yOffset = 0f;

        for (Integer pageId : pageObjIds) {
            String pageBody = slice(latin, objBounds.get(pageId));
            float pageHeight = extractPageHeight(pageBody);
            Map<String, Map<Integer, String>> fontCmaps = resolvePageFontCmaps(
                    latin, pdfBytes, objBounds, pageBody, cmapCache, totalDecompressed
            );
            List<Integer> contentIds = extractContentStreamIds(pageBody);
            if (contentIds.isEmpty()) {
                continue;
            }
            StringBuilder combinedStream = new StringBuilder();
            for (Integer cid : contentIds) {
                byte[] decoded = extractStreamBytes(latin, pdfBytes, objBounds.get(cid), totalDecompressed);
                if (decoded != null && decoded.length > 0) {
                    if (combinedStream.length() > 0) combinedStream.append('\n');
                    combinedStream.append(new String(decoded, StandardCharsets.ISO_8859_1));
                }
            }
            if (combinedStream.length() == 0) {
                continue;
            }

            PageParseResult parsed = parseContentStream(combinedStream.toString(), fontCmaps, pageHeight, yOffset);
            allTexts.addAll(parsed.texts);
            allRects.addAll(parsed.rects);
            allStrokes.addAll(parsed.strokes);
            yOffset += pageHeight + 40f;
        }

        if (allTexts.isEmpty()) {
            throw new RoadmapJsonUtils.RoadmapFormatException(
                    "This PDF has no selectable vector text (it may be a scanned image). "
                            + "Please upload a vector PDF downloaded directly from roadmap.sh, "
                            + "or use a starter template / .atlas.json file."
            );
        }

        String defaultTitle = resolveDefaultTitle(metaTitle, fallbackName);
        RoadmapNode.RoadmapDocument visualDoc = buildRoadmapShTree(allTexts, allRects, allStrokes, defaultTitle);
        if (visualDoc != null) {
            return visualDoc;
        }
        return buildTextFallbackTree(allTexts, defaultTitle);
    }

    @Nullable
    private static RoadmapNode.RoadmapDocument buildRoadmapShTree(
            @NonNull List<TextItem> texts,
            @NonNull List<ShapeRect> rects,
            @NonNull List<StrokeSeg> strokes,
            @NonNull String defaultTitle
    ) {
        List<ShapeRect> yellowBoxes = new ArrayList<>();
        List<ShapeRect> creamBoxes = new ArrayList<>();
        List<ShapeRect> indigoBoxes = new ArrayList<>();
        List<ShapeRect> whiteContainers = new ArrayList<>();
        List<ConnectorPath> blueConnectors = new ArrayList<>();
        List<PriorityDot> priorityDots = new ArrayList<>();

        for (ShapeRect r : rects) {
            float w = r.width();
            float h = r.height();
            if (isPurpleBadgeColor(r.r, r.g, r.b) && w >= 2f && w <= 22f && h >= 2f && h <= 22f) {
                priorityDots.add(new PriorityDot(r.cx(), r.cy(), Topic.PRIORITY_RECOMMENDED));
            } else if (isGreenBadgeColor(r.r, r.g, r.b) && w >= 2f && w <= 22f && h >= 2f && h <= 22f) {
                priorityDots.add(new PriorityDot(r.cx(), r.cy(), Topic.PRIORITY_ALTERNATIVE));
            } else if (isGreyBadgeColor(r.r, r.g, r.b) && w >= 2f && w <= 22f && h >= 2f && h <= 22f) {
                priorityDots.add(new PriorityDot(r.cx(), r.cy(), Topic.PRIORITY_OPTIONAL));
            } else if (isYellowBoxColor(r.r, r.g, r.b) && w >= 20f && h >= 10f) {
                yellowBoxes.add(r);
            } else if (isCreamBoxColor(r.r, r.g, r.b) && w >= 20f && h >= 10f) {
                creamBoxes.add(r);
            } else if (isIndigoBoxColor(r.r, r.g, r.b) && w >= 25f && h >= 12f) {
                indigoBoxes.add(r);
            } else if (isWhiteColor(r.r, r.g, r.b) && w >= 65f && h >= 42f && w <= 560f && h <= 560f) {
                whiteContainers.add(r);
            } else if (isConnectorBlue(r.r, r.g, r.b) && (w >= 5f || h >= 5f)) {
                blueConnectors.add(new ConnectorPath(r.sx, r.sy, r.ex, r.ey));
            }
        }

        // Need at least a few yellow/cream boxes to confirm roadmap.sh visual layout
        if (yellowBoxes.size() + creamBoxes.size() < 3) {
            return null;
        }

        List<StrokeSeg> blueStrokes = new ArrayList<>();
        for (StrokeSeg seg : strokes) {
            if (isConnectorBlue(seg.r, seg.g, seg.b)
                    && (Math.abs(seg.x2 - seg.x1) > 4f || Math.abs(seg.y2 - seg.y1) > 4f)) {
                blueStrokes.add(seg);
                blueConnectors.add(new ConnectorPath(seg.x1, seg.y1, seg.x2, seg.y2));
            }
        }

        // Detect chrome containers (legend, roadmap.sh banner, footer "relevant tracks")
        List<ShapeRect> ignoredZones = new ArrayList<>();
        List<ShapeRect> groupContainers = new ArrayList<>();
        for (ShapeRect wc : whiteContainers) {
            String joined = joinTextsInside(texts, wc, 4f).toLowerCase(Locale.ROOT);
            if (isChromeText(joined)) {
                ignoredZones.add(wc);
            } else {
                groupContainers.add(wc);
            }
        }

        // Extract main title (largest font near the top, outside chrome)
        String rootTitle = defaultTitle;
        float bestTitleSize = 0f;
        for (TextItem t : texts) {
            if (isInsideAny(t.x, t.y, ignoredZones, 4f) || isChromeText(t.text.toLowerCase(Locale.ROOT))) {
                continue;
            }
            if (t.fontSize >= 18f && t.fontSize > bestTitleSize && t.y < 500f && t.text.length() <= 80) {
                bestTitleSize = t.fontSize;
                rootTitle = t.text.trim();
            }
        }

        // Build BoxNodes for yellow, indigo, cream boxes (filtering chrome & deduping identical overlaps)
        List<BoxNode> mainNodes = new ArrayList<>();
        List<BoxNode> subNodes = new ArrayList<>();
        Set<String> seenPositions = new HashSet<>();

        for (ShapeRect r : yellowBoxes) {
            BoxNode node = makeBoxNode(r, texts, priorityDots, ignoredZones, true, true, seenPositions);
            if (node != null) mainNodes.add(node);
        }
        for (ShapeRect r : indigoBoxes) {
            BoxNode node = makeBoxNode(r, texts, priorityDots, ignoredZones, false, false, seenPositions);
            if (node == null) continue;
            // Indigo boxes directly connected by solid blue spine strokes belong on the main spine
            if (touchesAnyStroke(node.rect, blueStrokes, 16f) && !isShortFooterLink(node.title)) {
                node.isMainSpine = true;
                mainNodes.add(node);
            } else {
                subNodes.add(node);
            }
        }
        for (ShapeRect r : creamBoxes) {
            BoxNode node = makeBoxNode(r, texts, priorityDots, ignoredZones, false, false, seenPositions);
            if (node != null) subNodes.add(node);
        }

        if (mainNodes.isEmpty() && subNodes.isEmpty()) {
            return null;
        }
        if (mainNodes.isEmpty()) {
            // Fallback: promote top-level items directly under root
            RoadmapNode root = new RoadmapNode(rootTitle, "Imported from roadmap.sh PDF.", "", "", Topic.PRIORITY_RECOMMENDED, 0);
            sortBoxNodes(subNodes);
            for (int i = 0; i < subNodes.size(); i++) {
                BoxNode b = subNodes.get(i);
                RoadmapNode child = new RoadmapNode(b.title, "", "", "", b.priority, i);
                child.depth = 1;
                root.children.add(child);
            }
            return new RoadmapNode.RoadmapDocument(
                    RoadmapJsonUtils.CURRENT_SCHEMA_VERSION,
                    rootTitle,
                    "Converted from PDF (" + (1 + subNodes.size()) + " topics).",
                    Collections.singletonList(root)
            );
        }

        sortBoxNodesByY(mainNodes);

        // Prefer yellow section nodes as parents for subtopics & group containers;
        // indigo boxes on roadmap.sh are cross-link pills (e.g., GraphQL, Basic Infrastructure).
        List<BoxNode> yellowMainNodes = new ArrayList<>();
        for (BoxNode m : mainNodes) {
            if (m.isYellow) {
                yellowMainNodes.add(m);
            }
        }
        List<BoxNode> ownerCandidates = yellowMainNodes.isEmpty() ? mainNodes : yellowMainNodes;

        // Build RoadmapNode wrappers for each main spine node
        Map<BoxNode, RoadmapNode> mainMap = new HashMap<>();
        for (int i = 0; i < mainNodes.size(); i++) {
            BoxNode m = mainNodes.get(i);
            RoadmapNode rm = new RoadmapNode(m.title, "", "", "", m.priority, i);
            rm.depth = 1;
            mainMap.put(m, rm);
        }

        // Build a lookup of all box rects so group labels never borrow text from neighboring topic boxes
        List<BoxNode> allBoxNodes = new ArrayList<>(mainNodes.size() + subNodes.size());
        allBoxNodes.addAll(mainNodes);
        allBoxNodes.addAll(subNodes);

        // Detect group labels directly above or inside top of white containers
        Map<ShapeRect, List<BoxNode>> containerMembers = new HashMap<>();
        Set<BoxNode> groupedSubNodes = new HashSet<>();
        for (ShapeRect gc : groupContainers) {
            List<BoxNode> members = new ArrayList<>();
            for (BoxNode sn : subNodes) {
                if (containsCenter(gc, sn.rect, 6f)) {
                    members.add(sn);
                }
            }
            if (members.size() >= 2) {
                containerMembers.put(gc, members);
                groupedSubNodes.addAll(members);
            }
        }

        // Attach grouped white containers to their directly overlapping/connected/nearest main spine node
        for (Map.Entry<ShapeRect, List<BoxNode>> entry : containerMembers.entrySet()) {
            ShapeRect gc = entry.getKey();
            List<BoxNode> members = entry.getValue();
            sortBoxNodes(members);
            BoxNode directHeader = findHeaderMainNodeAbove(gc, ownerCandidates);
            BoxNode owner = directHeader != null
                    ? directHeader
                    : findOwnerMainNodeByConnector(gc, ownerCandidates, blueConnectors);
            if (owner == null) {
                owner = findOwnerMainNodeByProximity(gc, ownerCandidates);
            }
            RoadmapNode ownerNode = mainMap.get(owner);
            String groupLabel = directHeader != null
                    ? null // Main spine box IS the container header (e.g., Message Brokers, Search Engines)
                    : findGroupLabel(gc, texts, members, allBoxNodes, ignoredZones);

            if (groupLabel != null && !groupLabel.isEmpty()
                    && !groupLabel.equalsIgnoreCase(owner.title)) {
                RoadmapNode groupNode = new RoadmapNode(
                        groupLabel, "", "", "", Topic.PRIORITY_NONE, ownerNode.children.size()
                );
                groupNode.depth = 2;
                for (int i = 0; i < members.size(); i++) {
                    BoxNode sn = members.get(i);
                    RoadmapNode child = new RoadmapNode(sn.title, "", "", "", sn.priority, i);
                    child.depth = 3;
                    groupNode.children.add(child);
                }
                ownerNode.children.add(groupNode);
            } else {
                for (BoxNode sn : members) {
                    RoadmapNode child = new RoadmapNode(sn.title, "", "", "", sn.priority, ownerNode.children.size());
                    child.depth = 2;
                    ownerNode.children.add(child);
                }
            }
        }

        // Attach ungrouped cream & non-spine indigo boxes:
        // Step 1: exact directed connector endpoints
        List<BoxNode> remainingSubs = new ArrayList<>();
        for (BoxNode sn : subNodes) {
            if (!groupedSubNodes.contains(sn)) {
                remainingSubs.add(sn);
            }
        }
        sortBoxNodes(remainingSubs);

        Map<BoxNode, BoxNode> subOwnerMap = new HashMap<>();
        for (BoxNode sn : remainingSubs) {
            BoxNode directOwner = findOwnerMainNodeByConnector(sn.rect, ownerCandidates, blueConnectors);
            if (directOwner != null) {
                subOwnerMap.put(sn, directOwner);
            }
        }

        // Step 2: propagate ownership across tight adjacent cream grids (e.g. languages, caching, security)
        for (int pass = 0; pass < 6; pass++) {
            boolean changed = false;
            for (BoxNode sn : remainingSubs) {
                if (subOwnerMap.containsKey(sn)) continue;
                BoxNode bestNeighborOwner = null;
                float bestGap = Float.MAX_VALUE;
                for (BoxNode other : remainingSubs) {
                    BoxNode otherOwner = subOwnerMap.get(other);
                    if (otherOwner == null) continue;
                    float gap = rectEdgeGap(sn.rect, other.rect);
                    if (gap <= 10f && gap < bestGap) {
                        bestGap = gap;
                        bestNeighborOwner = otherOwner;
                    }
                }
                if (bestNeighborOwner != null) {
                    subOwnerMap.put(sn, bestNeighborOwner);
                    changed = true;
                }
            }
            if (!changed) break;
        }

        // Step 3: fallback to weighted proximity for any truly standalone box
        for (BoxNode sn : remainingSubs) {
            BoxNode owner = subOwnerMap.get(sn);
            if (owner == null) {
                owner = findOwnerMainNodeByProximity(sn.rect, ownerCandidates);
            }
            RoadmapNode ownerNode = mainMap.get(owner);
            RoadmapNode child = new RoadmapNode(sn.title, "", "", "", sn.priority, ownerNode.children.size());
            child.depth = 2;
            ownerNode.children.add(child);
        }

        // Build final tree under rootTitle, collapsing depth >= 1 when large
        RoadmapNode root = new RoadmapNode(
                rootTitle,
                "Converted directly from roadmap.sh PDF.",
                "",
                "",
                Topic.PRIORITY_RECOMMENDED,
                0
        );
        root.depth = 0;
        for (int i = 0; i < mainNodes.size(); i++) {
            RoadmapNode rm = mainMap.get(mainNodes.get(i));
            rm.orderIndex = i;
            root.children.add(rm);
        }

        RoadmapNode.RoadmapDocument doc = new RoadmapNode.RoadmapDocument(
                RoadmapJsonUtils.CURRENT_SCHEMA_VERSION,
                rootTitle,
                "Converted from PDF — review or uncheck branches before importing.",
                Collections.singletonList(root)
        );
        int total = doc.countTotalNodes();
        if (total > 25) {
            root.expanded = true;
            for (RoadmapNode child : root.children) {
                child.expanded = false;
                for (RoadmapNode grand : child.children) {
                    grand.expanded = false;
                }
            }
        }
        return doc;
    }

    @NonNull
    private static RoadmapNode.RoadmapDocument buildTextFallbackTree(
            @NonNull List<TextItem> texts,
            @NonNull String defaultTitle
    ) {
        List<TextItem> sorted = new ArrayList<>(texts);
        sorted.sort((a, b) -> {
            int yc = Float.compare(Math.round(a.y / 8f), Math.round(b.y / 8f));
            return yc != 0 ? yc : Float.compare(a.x, b.x);
        });

        // Use most common (mode) font size as body size so headings stay distinct even in short PDFs
        Map<Integer, Integer> sizeFreq = new HashMap<>();
        int bodyTenths = 120;
        int bestFreq = 0;
        for (TextItem t : sorted) {
            if (!t.text.trim().isEmpty()) {
                int bucket = Math.round(t.fontSize * 2f);
                int f = sizeFreq.getOrDefault(bucket, 0) + 1;
                sizeFreq.put(bucket, f);
                if (f > bestFreq || (f == bestFreq && bucket < bodyTenths)) {
                    bestFreq = f;
                    bodyTenths = bucket;
                }
            }
        }
        float bodySize = bodyTenths / 2f;

        RoadmapNode root = new RoadmapNode(defaultTitle, "Extracted from PDF text.", "", "", Topic.PRIORITY_NONE, 0);
        RoadmapNode currentSection = null;
        Set<String> seen = new HashSet<>();

        for (TextItem t : sorted) {
            String clean = t.text.trim();
            if (clean.length() < 2 || clean.length() > 100 || isChromeText(clean.toLowerCase(Locale.ROOT))) {
                continue;
            }
            if (!seen.add(clean.toLowerCase(Locale.ROOT))) {
                continue;
            }
            if (t.fontSize > bodySize + 1.5f) {
                if (clean.equalsIgnoreCase(defaultTitle) && root.children.isEmpty()) {
                    continue;
                }
                currentSection = new RoadmapNode(clean, "", "", "", Topic.PRIORITY_RECOMMENDED, root.children.size());
                currentSection.depth = 1;
                root.children.add(currentSection);
            } else if (currentSection != null && currentSection.children.size() < 25) {
                RoadmapNode item = new RoadmapNode(clean, "", "", "", Topic.PRIORITY_NONE, currentSection.children.size());
                item.depth = 2;
                currentSection.children.add(item);
            } else if (root.children.size() < 40) {
                RoadmapNode item = new RoadmapNode(clean, "", "", "", Topic.PRIORITY_NONE, root.children.size());
                item.depth = 1;
                root.children.add(item);
            }
        }
        return new RoadmapNode.RoadmapDocument(
                RoadmapJsonUtils.CURRENT_SCHEMA_VERSION,
                defaultTitle,
                "Extracted from PDF headings and text lines.",
                Collections.singletonList(root)
        );
    }

    @Nullable
    private static BoxNode makeBoxNode(
            @NonNull ShapeRect rect,
            @NonNull List<TextItem> texts,
            @NonNull List<PriorityDot> priorityDots,
            @NonNull List<ShapeRect> ignoredZones,
            boolean isMainSpine,
            boolean isYellow,
            @NonNull Set<String> seenPositions
    ) {
        if (isInsideAny(rect.cx(), rect.cy(), ignoredZones, 4f)) {
            return null;
        }
        String label = joinTextsInside(texts, rect, 8f).trim();
        if (label.isEmpty() || isChromeText(label.toLowerCase(Locale.ROOT))) {
            return null;
        }
        String posKey = Math.round(rect.x1 / 6f) + ":" + Math.round(rect.y1 / 6f) + ":" + label.toLowerCase(Locale.ROOT);
        if (!seenPositions.add(posKey)) {
            return null;
        }
        String priority = findPriorityForBox(rect, priorityDots);
        return new BoxNode(rect, label, priority, isMainSpine, isYellow);
    }

    @NonNull
    private static String findPriorityForBox(@NonNull ShapeRect box, @NonNull List<PriorityDot> dots) {
        float bestDist = Float.MAX_VALUE;
        String bestPriority = Topic.PRIORITY_NONE;
        for (PriorityDot dot : dots) {
            if (dot.x >= box.x1 - 12f && dot.x <= box.x2 + 12f
                    && dot.y >= box.y1 - 12f && dot.y <= box.y2 + 12f) {
                float dx = Math.max(0f, Math.max(box.x1 - dot.x, dot.x - box.x2));
                float dy = Math.max(0f, Math.max(box.y1 - dot.y, dot.y - box.y2));
                float d = dx * dx + dy * dy;
                if (d < bestDist) {
                    bestDist = d;
                    bestPriority = dot.priority;
                }
            }
        }
        return bestPriority;
    }

    @Nullable
    private static BoxNode findHeaderMainNodeAbove(@NonNull ShapeRect container, @NonNull List<BoxNode> mainNodes) {
        BoxNode best = null;
        float bestGap = Float.MAX_VALUE;
        for (BoxNode m : mainNodes) {
            float overlapX = Math.min(container.x2, m.rect.x2) - Math.max(container.x1, m.rect.x1);
            float minW = Math.min(container.width(), m.rect.width());
            if (overlapX < minW * 0.45f) continue;
            // Container top either starts inside/on the header box or slightly below it
            float gap = container.y1 - m.rect.y1;
            if (gap >= -6f && gap <= m.rect.height() + 18f && gap < bestGap) {
                bestGap = gap;
                best = m;
            }
        }
        return best;
    }

    @Nullable
    private static BoxNode findOwnerMainNodeByConnector(
            @NonNull ShapeRect target,
            @NonNull List<BoxNode> mainNodes,
            @NonNull List<ConnectorPath> connectors
    ) {
        final float pad = 9f;
        BoxNode best = null;
        float bestDist = Float.MAX_VALUE;
        for (ConnectorPath c : connectors) {
            boolean startOnTarget = pointNearRect(c.x1, c.y1, target, pad);
            boolean endOnTarget = pointNearRect(c.x2, c.y2, target, pad);
            if (!startOnTarget && !endOnTarget) continue;

            float otherX = startOnTarget ? c.x2 : c.x1;
            float otherY = startOnTarget ? c.y2 : c.y1;
            for (BoxNode m : mainNodes) {
                if (pointNearRect(otherX, otherY, m.rect, pad)) {
                    float d = rectEdgeGap(target, m.rect);
                    if (d < bestDist) {
                        bestDist = d;
                        best = m;
                    }
                }
            }
        }
        return best;
    }

    @NonNull
    private static BoxNode findOwnerMainNodeByProximity(
            @NonNull ShapeRect target,
            @NonNull List<BoxNode> mainNodes
    ) {
        BoxNode best = mainNodes.get(0);
        float bestScore = Float.MAX_VALUE;
        for (BoxNode m : mainNodes) {
            float dx = Math.abs(target.cx() - m.rect.cx());
            float dy = Math.abs(target.cy() - m.rect.cy());
            float score = dy * 2.2f + dx * 0.7f;
            if (score < bestScore) {
                bestScore = score;
                best = m;
            }
        }
        return best;
    }

    private static float rectEdgeGap(@NonNull ShapeRect a, @NonNull ShapeRect b) {
        float dx = Math.max(0f, Math.max(a.x1 - b.x2, b.x1 - a.x2));
        float dy = Math.max(0f, Math.max(a.y1 - b.y2, b.y1 - a.y2));
        return (float) Math.hypot(dx, dy);
    }

    @Nullable
    private static String findGroupLabel(
            @NonNull ShapeRect container,
            @NonNull List<TextItem> texts,
            @NonNull List<BoxNode> members,
            @NonNull List<BoxNode> allBoxes,
            @NonNull List<ShapeRect> ignoredZones
    ) {
        float topMemberY = Float.MAX_VALUE;
        for (BoxNode m : members) {
            topMemberY = Math.min(topMemberY, m.rect.y1);
        }
        TextItem best = null;
        float bestDist = Float.MAX_VALUE;
        for (TextItem t : texts) {
            if (isInsideAny(t.x, t.y, ignoredZones, 4f)) continue;
            if (t.x < container.x1 - 12f || t.x > container.x2 + 12f) continue;
            if (t.y < container.y1 - 22f || t.y > topMemberY + 4f) continue;
            if (t.text.trim().length() > 45 || isChromeText(t.text.toLowerCase(Locale.ROOT))) continue;
            boolean insideAnyBox = false;
            for (BoxNode b : allBoxes) {
                if (t.x >= b.rect.x1 - 6f && t.x <= b.rect.x2 + 6f
                        && t.y >= b.rect.y1 - 6f && t.y <= b.rect.y2 + 6f) {
                    insideAnyBox = true;
                    break;
                }
            }
            if (insideAnyBox) continue;
            float dist = Math.abs(t.y - container.y1);
            if (dist < bestDist) {
                bestDist = dist;
                best = t;
            }
        }
        return best != null ? best.text.trim() : null;
    }

    @NonNull
    private static String joinTextsInside(@NonNull List<TextItem> texts, @NonNull ShapeRect box, float pad) {
        List<TextItem> hits = new ArrayList<>();
        for (TextItem t : texts) {
            if (t.x >= box.x1 - pad && t.x <= box.x2 + pad
                    && t.y >= box.y1 - (pad + 2f) && t.y <= box.y2 + (pad + 2f)) {
                hits.add(t);
            }
        }
        if (hits.isEmpty()) return "";
        hits.sort((a, b) -> {
            int yc = Float.compare(Math.round(a.y / 6f), Math.round(b.y / 6f));
            return yc != 0 ? yc : Float.compare(a.x, b.x);
        });
        StringBuilder sb = new StringBuilder();
        for (TextItem h : hits) {
            String part = h.text.trim();
            if (!part.isEmpty()) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(part);
            }
        }
        return sb.toString();
    }

    private static boolean isChromeText(@NonNull String lower) {
        return lower.contains("personal recommendation")
                || lower.contains("alternative option")
                || lower.contains("order not strict")
                || lower.contains("find the detailed version")
                || lower.contains("along with other similar")
                || lower.contains("visit beginner friendly")
                || lower.contains("relevant tracks")
                || lower.equals("roadmap.sh")
                || lower.startsWith("visit the ")
                || lower.contains("observable items that can")
                || lower.contains("help in debugging and");
    }

    private static boolean isShortFooterLink(@NonNull String title) {
        String lower = title.toLowerCase(Locale.ROOT);
        return lower.equals("roadmap.sh");
    }

    private static boolean isYellowBoxColor(float r, float g, float b) {
        return r >= 0.85f && g >= 0.80f && b <= 0.30f;
    }

    private static boolean isCreamBoxColor(float r, float g, float b) {
        return r >= 0.90f && g >= 0.78f && b >= 0.42f && b <= 0.78f;
    }

    private static boolean isIndigoBoxColor(float r, float g, float b) {
        return r <= 0.40f && g <= 0.35f && b >= 0.65f;
    }

    private static boolean isWhiteColor(float r, float g, float b) {
        return r >= 0.96f && g >= 0.96f && b >= 0.96f;
    }

    private static boolean isConnectorBlue(float r, float g, float b) {
        return b >= 0.65f && b > r + 0.25f && g >= 0.20f && g <= 0.72f;
    }

    private static boolean isPurpleBadgeColor(float r, float g, float b) {
        return b >= 0.75f && r >= 0.35f && r <= 0.75f && g <= 0.50f;
    }

    private static boolean isGreenBadgeColor(float r, float g, float b) {
        return g > r + 0.08f && g > b + 0.08f && g >= 0.35f;
    }

    private static boolean isGreyBadgeColor(float r, float g, float b) {
        return Math.abs(r - g) <= 0.08f && Math.abs(g - b) <= 0.08f && r >= 0.35f && r <= 0.82f;
    }

    private static boolean isInsideAny(float x, float y, @NonNull List<ShapeRect> boxes, float pad) {
        for (ShapeRect b : boxes) {
            if (x >= b.x1 - pad && x <= b.x2 + pad && y >= b.y1 - pad && y <= b.y2 + pad) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsCenter(@NonNull ShapeRect outer, @NonNull ShapeRect inner, float pad) {
        float cx = inner.cx();
        float cy = inner.cy();
        return cx >= outer.x1 - pad && cx <= outer.x2 + pad && cy >= outer.y1 - pad && cy <= outer.y2 + pad;
    }

    private static boolean rectsTouch(@NonNull ShapeRect a, @NonNull ShapeRect b, float pad) {
        return a.x1 - pad <= b.x2 && a.x2 + pad >= b.x1
                && a.y1 - pad <= b.y2 && a.y2 + pad >= b.y1;
    }

    private static boolean pointNearRect(float x, float y, @NonNull ShapeRect r, float pad) {
        return x >= r.x1 - pad && x <= r.x2 + pad && y >= r.y1 - pad && y <= r.y2 + pad;
    }

    private static boolean touchesAnyStroke(@NonNull ShapeRect r, @NonNull List<StrokeSeg> strokes, float pad) {
        for (StrokeSeg s : strokes) {
            if (pointNearRect(s.x1, s.y1, r, pad) || pointNearRect(s.x2, s.y2, r, pad)) {
                return true;
            }
        }
        return false;
    }

    private static float centerDistance(@NonNull ShapeRect a, @NonNull ShapeRect b) {
        float dx = a.cx() - b.cx();
        float dy = a.cy() - b.cy();
        return (float) Math.hypot(dx, dy);
    }

    private static void sortBoxNodesByY(@NonNull List<BoxNode> nodes) {
        nodes.sort((a, b) -> {
            int yc = Float.compare(a.rect.y1, b.rect.y1);
            return yc != 0 ? yc : Float.compare(a.rect.x1, b.rect.x1);
        });
    }

    private static void sortBoxNodes(@NonNull List<BoxNode> nodes) {
        nodes.sort(Comparator.comparingInt((BoxNode n) -> Math.round(n.rect.y1 / 14f))
                .thenComparingDouble(n -> n.rect.x1));
    }

    @NonNull
    private static PageParseResult parseContentStream(
            @NonNull String content,
            @NonNull Map<String, Map<Integer, String>> fontCmaps,
            float pageHeight,
            float yOffset
    ) {
        List<TextItem> texts = new ArrayList<>();
        List<ShapeRect> rects = new ArrayList<>();
        List<StrokeSeg> strokes = new ArrayList<>();

        List<float[]> stateStack = new ArrayList<>();
        float[] ctm = new float[]{1f, 0f, 0f, 1f, 0f, 0f};
        float fillR = 0f, fillG = 0f, fillB = 0f;
        float strokeR = 0f, strokeG = 0f, strokeB = 0f;

        List<float[]> curPathPoints = new ArrayList<>();
        List<String> args = new ArrayList<>();
        boolean inText = false;
        String curFont = "";
        float curFontSize = 12f;
        float textX = 0f, textY = 0f;
        float lineStartX = 0f, lineStartY = 0f;
        float leading = 14f;
        boolean hasOrigin = false;
        StringBuilder curText = new StringBuilder();

        int n = content.length();
        int i = 0;
        while (i < n) {
            char ch = content.charAt(i);
            if (ch <= ' ') {
                i++;
                continue;
            }
            if (ch == '%') {
                while (i < n && content.charAt(i) != '\n' && content.charAt(i) != '\r') i++;
                continue;
            }
            if (ch == '(') {
                int start = i;
                int depth = 1;
                i++;
                while (i < n && depth > 0) {
                    char c = content.charAt(i++);
                    if (c == '\\' && i < n) {
                        i++;
                    } else if (c == '(') {
                        depth++;
                    } else if (c == ')') {
                        depth--;
                    }
                }
                args.add(content.substring(start, i));
                continue;
            }
            if (ch == '<') {
                if (i + 1 < n && content.charAt(i + 1) == '<') {
                    i += 2;
                    continue;
                }
                int start = i;
                i++;
                while (i < n && content.charAt(i) != '>') i++;
                if (i < n) i++;
                args.add(content.substring(start, i));
                continue;
            }
            if (ch == '>') {
                i++;
                continue;
            }
            if (ch == '[') {
                int start = i;
                int depth = 1;
                i++;
                while (i < n && depth > 0) {
                    char c = content.charAt(i++);
                    if (c == '[') depth++;
                    else if (c == ']') depth--;
                    else if (c == '(') {
                        int pDepth = 1;
                        while (i < n && pDepth > 0) {
                            char pc = content.charAt(i++);
                            if (pc == '\\' && i < n) i++;
                            else if (pc == '(') pDepth++;
                            else if (pc == ')') pDepth--;
                        }
                    }
                }
                args.add(content.substring(start, i));
                continue;
            }
            if (ch == '/') {
                int start = i;
                i++;
                while (i < n && !isDelimiterOrSpace(content.charAt(i))) i++;
                args.add(content.substring(start, i));
                continue;
            }
            if (isNumberStart(ch, content, i)) {
                int start = i;
                i++;
                while (i < n && !isDelimiterOrSpace(content.charAt(i))) i++;
                args.add(content.substring(start, i));
                continue;
            }

            // Operator token
            int start = i;
            i++;
            while (i < n && !isDelimiterOrSpace(content.charAt(i))) i++;
            String op = content.substring(start, i);

            switch (op) {
                case "q":
                    stateStack.add(new float[]{
                            ctm[0], ctm[1], ctm[2], ctm[3], ctm[4], ctm[5],
                            fillR, fillG, fillB, strokeR, strokeG, strokeB
                    });
                    break;
                case "Q":
                    if (!stateStack.isEmpty()) {
                        float[] st = stateStack.remove(stateStack.size() - 1);
                        ctm = new float[]{st[0], st[1], st[2], st[3], st[4], st[5]};
                        fillR = st[6]; fillG = st[7]; fillB = st[8];
                        strokeR = st[9]; strokeG = st[10]; strokeB = st[11];
                    }
                    break;
                case "cm":
                    if (args.size() >= 6) {
                        int sz = args.size();
                        float[] m = new float[]{
                                parseF(args.get(sz - 6)), parseF(args.get(sz - 5)),
                                parseF(args.get(sz - 4)), parseF(args.get(sz - 3)),
                                parseF(args.get(sz - 2)), parseF(args.get(sz - 1))
                        };
                        ctm = mulMatrix(ctm, m);
                    }
                    break;
                case "rg":
                    if (args.size() >= 3) {
                        int sz = args.size();
                        fillR = parseF(args.get(sz - 3));
                        fillG = parseF(args.get(sz - 2));
                        fillB = parseF(args.get(sz - 1));
                    }
                    break;
                case "RG":
                    if (args.size() >= 3) {
                        int sz = args.size();
                        strokeR = parseF(args.get(sz - 3));
                        strokeG = parseF(args.get(sz - 2));
                        strokeB = parseF(args.get(sz - 1));
                    }
                    break;
                case "re":
                    if (args.size() >= 4) {
                        int sz = args.size();
                        float rx = parseF(args.get(sz - 4));
                        float ry = parseF(args.get(sz - 3));
                        float rw = parseF(args.get(sz - 2));
                        float rh = parseF(args.get(sz - 1));
                        curPathPoints.add(applyMatrix(ctm, rx, ry));
                        curPathPoints.add(applyMatrix(ctm, rx + rw, ry + rh));
                    }
                    break;
                case "m":
                case "l":
                    if (args.size() >= 2) {
                        int sz = args.size();
                        curPathPoints.add(applyMatrix(ctm, parseF(args.get(sz - 2)), parseF(args.get(sz - 1))));
                    }
                    break;
                case "c":
                    if (args.size() >= 6) {
                        int sz = args.size();
                        curPathPoints.add(applyMatrix(ctm, parseF(args.get(sz - 2)), parseF(args.get(sz - 1))));
                    }
                    break;
                case "f":
                case "f*":
                case "F":
                case "B":
                case "B*":
                    if (!curPathPoints.isEmpty()) {
                        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE;
                        float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
                        for (float[] pt : curPathPoints) {
                            minX = Math.min(minX, pt[0]);
                            maxX = Math.max(maxX, pt[0]);
                            minY = Math.min(minY, pt[1]);
                            maxY = Math.max(maxY, pt[1]);
                        }
                        float[] pFirst = curPathPoints.get(0);
                        float[] pLast = curPathPoints.get(curPathPoints.size() - 1);
                        // Flip Y to top-down
                        rects.add(new ShapeRect(
                                minX, (pageHeight - maxY) + yOffset,
                                maxX, (pageHeight - minY) + yOffset,
                                pFirst[0], (pageHeight - pFirst[1]) + yOffset,
                                pLast[0], (pageHeight - pLast[1]) + yOffset,
                                fillR, fillG, fillB
                        ));
                    }
                    curPathPoints.clear();
                    break;
                case "S":
                case "s":
                    if (curPathPoints.size() >= 2) {
                        float[] p0 = curPathPoints.get(0);
                        float[] p1 = curPathPoints.get(curPathPoints.size() - 1);
                        strokes.add(new StrokeSeg(
                                p0[0], (pageHeight - p0[1]) + yOffset,
                                p1[0], (pageHeight - p1[1]) + yOffset,
                                strokeR, strokeG, strokeB
                        ));
                    }
                    curPathPoints.clear();
                    break;
                case "n":
                    curPathPoints.clear();
                    break;
                case "BT":
                    inText = true;
                    curText.setLength(0);
                    hasOrigin = false;
                    break;
                case "ET":
                    if (inText && hasOrigin) {
                        String decoded = curText.toString().trim();
                        if (!decoded.isEmpty()) {
                            float[] screen = applyMatrix(ctm, textX, textY);
                            texts.add(new TextItem(
                                    screen[0], (pageHeight - screen[1]) + yOffset, curFontSize, decoded
                            ));
                        }
                    }
                    inText = false;
                    curText.setLength(0);
                    break;
                case "Tf":
                    if (inText && args.size() >= 2) {
                        int sz = args.size();
                        String fName = args.get(sz - 2);
                        curFont = fName.startsWith("/") ? fName.substring(1) : fName;
                        curFontSize = Math.abs(parseF(args.get(sz - 1)));
                    }
                    break;
                case "TL":
                    if (inText && !args.isEmpty()) {
                        leading = parseF(args.get(args.size() - 1));
                    }
                    break;
                case "Tm":
                    if (inText && args.size() >= 6) {
                        int sz = args.size();
                        textX = parseF(args.get(sz - 2));
                        textY = parseF(args.get(sz - 1));
                        lineStartX = textX;
                        lineStartY = textY;
                        hasOrigin = true;
                    }
                    break;
                case "TD":
                case "Td":
                    if (inText && args.size() >= 2) {
                        int sz = args.size();
                        float dx = parseF(args.get(sz - 2));
                        float dy = parseF(args.get(sz - 1));
                        if ("TD".equals(op)) leading = -dy;
                        if (!hasOrigin) {
                            textX = dx;
                            textY = dy;
                            lineStartX = dx;
                            lineStartY = dy;
                            hasOrigin = true;
                        } else if (Math.abs(dy) > 2f && curText.length() > 0) {
                            // Emit previous line before jumping to new line
                            float[] screen = applyMatrix(ctm, textX, textY);
                            String decoded = curText.toString().trim();
                            if (!decoded.isEmpty()) {
                                texts.add(new TextItem(screen[0], (pageHeight - screen[1]) + yOffset, curFontSize, decoded));
                            }
                            curText.setLength(0);
                            lineStartX += dx;
                            lineStartY += dy;
                            textX = lineStartX;
                            textY = lineStartY;
                        }
                    }
                    break;
                case "T*":
                    if (inText && hasOrigin && curText.length() > 0) {
                        float[] screen = applyMatrix(ctm, textX, textY);
                        String decoded = curText.toString().trim();
                        if (!decoded.isEmpty()) {
                            texts.add(new TextItem(screen[0], (pageHeight - screen[1]) + yOffset, curFontSize, decoded));
                        }
                        curText.setLength(0);
                        lineStartY -= leading;
                        textX = lineStartX;
                        textY = lineStartY;
                    }
                    break;
                case "Tj":
                    if (inText && !args.isEmpty()) {
                        curText.append(decodePdfStringToken(args.get(args.size() - 1), fontCmaps.get(curFont)));
                    }
                    break;
                case "TJ":
                    if (inText && !args.isEmpty()) {
                        curText.append(decodeTjArray(args.get(args.size() - 1), fontCmaps.get(curFont)));
                    }
                    break;
                default:
                    break;
            }
            args.clear();
        }
        return new PageParseResult(texts, rects, strokes);
    }

    @NonNull
    private static String decodeTjArray(@NonNull String arrayTok, @Nullable Map<Integer, String> cmap) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        int n = arrayTok.length();
        while (i < n) {
            char c = arrayTok.charAt(i);
            if (c == '<') {
                int start = i;
                i++;
                while (i < n && arrayTok.charAt(i) != '>') i++;
                if (i < n) i++;
                sb.append(decodePdfStringToken(arrayTok.substring(start, i), cmap));
            } else if (c == '(') {
                int start = i;
                int depth = 1;
                i++;
                while (i < n && depth > 0) {
                    char pc = arrayTok.charAt(i++);
                    if (pc == '\\' && i < n) i++;
                    else if (pc == '(') depth++;
                    else if (pc == ')') depth--;
                }
                sb.append(decodePdfStringToken(arrayTok.substring(start, i), cmap));
            } else if (c == '-' && i + 1 < n && Character.isDigit(arrayTok.charAt(i + 1))) {
                int start = i++;
                while (i < n && (Character.isDigit(arrayTok.charAt(i)) || arrayTok.charAt(i) == '.')) i++;
                if (parseF(arrayTok.substring(start, i)) < -180f) {
                    sb.append(' ');
                }
            } else {
                i++;
            }
        }
        return sb.toString();
    }

    @NonNull
    private static String decodePdfStringToken(@NonNull String tok, @Nullable Map<Integer, String> cmap) {
        if (tok.startsWith("<") && tok.endsWith(">")) {
            String hex = tok.substring(1, tok.length() - 1).replaceAll("\\s+", "");
            if (cmap != null && !cmap.isEmpty() && hex.length() >= 4 && hex.length() % 4 == 0) {
                StringBuilder sb = new StringBuilder(hex.length() / 4);
                for (int i = 0; i + 4 <= hex.length(); i += 4) {
                    int code = Integer.parseInt(hex.substring(i, i + 4), 16);
                    String mapped = cmap.get(code);
                    if (mapped != null) {
                        sb.append(mapped);
                    }
                }
                return sb.toString();
            }
            StringBuilder sb = new StringBuilder(hex.length() / 2);
            for (int i = 0; i + 2 <= hex.length(); i += 2) {
                int b = Integer.parseInt(hex.substring(i, i + 2), 16);
                if (b >= 0x20 && b < 0x7F) sb.append((char) b);
            }
            return sb.toString();
        }
        if (tok.startsWith("(") && tok.endsWith(")")) {
            String inner = tok.substring(1, tok.length() - 1);
            StringBuilder sb = new StringBuilder(inner.length());
            for (int i = 0; i < inner.length(); i++) {
                char c = inner.charAt(i);
                if (c == '\\' && i + 1 < inner.length()) {
                    char next = inner.charAt(++i);
                    switch (next) {
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case '(': case ')': case '\\': sb.append(next); break;
                        default: sb.append(next); break;
                    }
                } else {
                    sb.append(c);
                }
            }
            return sb.toString();
        }
        return "";
    }

    @NonNull
    private static Map<String, Map<Integer, String>> resolvePageFontCmaps(
            @NonNull String latin,
            @NonNull byte[] pdfBytes,
            @NonNull Map<Integer, int[]> objBounds,
            @NonNull String pageBody,
            @NonNull Map<Integer, Map<Integer, String>> cmapCache,
            @NonNull int[] totalDecompressed
    ) {
        Map<String, Map<Integer, String>> result = new HashMap<>();
        String fontDictSource = pageBody;
        Matcher resRef = Pattern.compile("/Resources\\s+(\\d+)\\s+\\d+\\s+R").matcher(pageBody);
        if (resRef.find()) {
            int[] resBounds = objBounds.get(Integer.parseInt(resRef.group(1)));
            if (resBounds != null) fontDictSource = slice(latin, resBounds);
        }
        Matcher fontBlock = Pattern.compile("/Font\\s*<<([^>]+)>>").matcher(fontDictSource);
        String fontScan = fontBlock.find() ? fontBlock.group(1) : fontDictSource;

        Matcher refMatcher = FONT_REF_PATTERN.matcher(fontScan);
        while (refMatcher.find()) {
            String fName = refMatcher.group(1);
            int fObjId = Integer.parseInt(refMatcher.group(2));
            int[] fBounds = objBounds.get(fObjId);
            if (fBounds == null) continue;
            String fBody = slice(latin, fBounds);
            Matcher tuMatcher = TO_UNICODE_PATTERN.matcher(fBody);
            if (tuMatcher.find()) {
                int tuId = Integer.parseInt(tuMatcher.group(1));
                Map<Integer, String> cmap = cmapCache.get(tuId);
                if (cmap == null) {
                    byte[] rawCmap = extractStreamBytes(latin, pdfBytes, objBounds.get(tuId), totalDecompressed);
                    if (rawCmap != null) {
                        cmap = parseToUnicodeCmap(new String(rawCmap, StandardCharsets.ISO_8859_1));
                        cmapCache.put(tuId, cmap);
                    }
                }
                if (cmap != null && !cmap.isEmpty()) {
                    result.put(fName, cmap);
                }
            }
        }
        return result;
    }

    @NonNull
    private static Map<Integer, String> parseToUnicodeCmap(@NonNull String text) {
        Map<Integer, String> map = new HashMap<>();
        Matcher charBlocks = BFCHAR_BLOCK.matcher(text);
        while (charBlocks.find()) {
            Matcher pairs = BFCHAR_PAIR.matcher(charBlocks.group(1));
            while (pairs.find()) {
                int code = Integer.parseInt(pairs.group(1), 16);
                String decoded = decodeUtf16BeHex(pairs.group(2));
                if (!decoded.isEmpty()) {
                    map.put(code, decoded);
                }
            }
        }
        Matcher rangeBlocks = BFRANGE_BLOCK.matcher(text);
        while (rangeBlocks.find()) {
            String block = rangeBlocks.group(1);
            Matcher triples = BFRANGE_TRIPLE.matcher(block);
            while (triples.find()) {
                int start = Integer.parseInt(triples.group(1), 16);
                int end = Integer.parseInt(triples.group(2), 16);
                int dst = Integer.parseInt(triples.group(3), 16);
                int span = Math.min(end - start, 4096);
                for (int k = 0; k <= span; k++) {
                    map.put(start + k, new String(Character.toChars(dst + k)));
                }
            }
            Matcher arrays = BFRANGE_ARRAY.matcher(block);
            while (arrays.find()) {
                int start = Integer.parseInt(arrays.group(1), 16);
                Matcher hexes = HEX_TOKEN.matcher(arrays.group(3));
                int offset = 0;
                while (hexes.find()) {
                    String decoded = decodeUtf16BeHex(hexes.group(1));
                    if (!decoded.isEmpty()) {
                        map.put(start + offset, decoded);
                    }
                    offset++;
                }
            }
        }
        return map;
    }

    @NonNull
    private static String decodeUtf16BeHex(@NonNull String hex) {
        int len = hex.length();
        if (len == 0 || len % 2 != 0) return "";
        byte[] bytes = new byte[len / 2];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return bytes.length == 1
                ? String.valueOf((char) (bytes[0] & 0xFF))
                : new String(bytes, StandardCharsets.UTF_16BE);
    }

    @NonNull
    private static List<Integer> extractContentStreamIds(@NonNull String pageBody) {
        List<Integer> ids = new ArrayList<>();
        Matcher arr = CONTENTS_ARRAY_PATTERN.matcher(pageBody);
        if (arr.find()) {
            Matcher ref = REF_PATTERN.matcher(arr.group(1));
            while (ref.find()) {
                ids.add(Integer.parseInt(ref.group(1)));
            }
            return ids;
        }
        Matcher single = CONTENTS_SINGLE_PATTERN.matcher(pageBody);
        if (single.find()) {
            ids.add(Integer.parseInt(single.group(1)));
        }
        return ids;
    }

    @Nullable
    private static byte[] extractStreamBytes(
            @NonNull String latin,
            @NonNull byte[] pdfBytes,
            @Nullable int[] bounds,
            @NonNull int[] totalDecompressed
    ) {
        if (bounds == null) return null;
        String objText = slice(latin, bounds);
        int streamIdx = objText.indexOf("stream");
        if (streamIdx < 0) return null;
        int dataStart = streamIdx + 6;
        if (dataStart < objText.length() && objText.charAt(dataStart) == '\r') dataStart++;
        if (dataStart < objText.length() && objText.charAt(dataStart) == '\n') dataStart++;

        int endIdx = objText.lastIndexOf("endstream");
        if (endIdx <= dataStart) return null;
        int dataEnd = endIdx;
        if (dataEnd > dataStart && objText.charAt(dataEnd - 1) == '\n') dataEnd--;
        if (dataEnd > dataStart && objText.charAt(dataEnd - 1) == '\r') dataEnd--;

        int absStart = bounds[0] + dataStart;
        int absEnd = bounds[0] + dataEnd;
        int len = absEnd - absStart;
        if (len <= 0) return null;

        String header = objText.substring(0, streamIdx);
        boolean isFlate = header.contains("/FlateDecode");
        if (!isFlate) {
            if (len > MAX_DECOMPRESSED_STREAM_BYTES || totalDecompressed[0] + len > MAX_TOTAL_DECOMPRESSED_BYTES) {
                return null;
            }
            totalDecompressed[0] += len;
            byte[] raw = new byte[len];
            System.arraycopy(pdfBytes, absStart, raw, 0, len);
            return raw;
        }

        Inflater inflater = new Inflater();
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            inflater.setInput(pdfBytes, absStart, len);
            byte[] buf = new byte[8192];
            while (!inflater.finished()) {
                int count = inflater.inflate(buf);
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break;
                }
                if (out.size() + count > MAX_DECOMPRESSED_STREAM_BYTES
                        || totalDecompressed[0] + out.size() + count > MAX_TOTAL_DECOMPRESSED_BYTES) {
                    return null;
                }
                out.write(buf, 0, count);
            }
            totalDecompressed[0] += out.size();
            return out.toByteArray();
        } catch (DataFormatException | IOException ignored) {
            return null;
        } finally {
            inflater.end();
        }
    }

    @NonNull
    private static Map<Integer, int[]> indexObjects(@NonNull String latin) {
        Map<Integer, int[]> map = new HashMap<>();
        Matcher m = OBJ_PATTERN.matcher(latin);
        while (m.find()) {
            int id = Integer.parseInt(m.group(1));
            map.put(id, new int[]{m.start(2), m.end(2)});
        }
        return map;
    }

    @NonNull
    private static String slice(@NonNull String latin, @NonNull int[] bounds) {
        return latin.substring(bounds[0], bounds[1]);
    }

    private static float extractPageHeight(@NonNull String pageBody) {
        Matcher m = MEDIABOX_PATTERN.matcher(pageBody);
        if (m.find()) {
            float y1 = parseF(m.group(2));
            float y2 = parseF(m.group(4));
            float h = Math.abs(y2 - y1);
            if (h > 50f) return h;
        }
        return 1000f;
    }

    @Nullable
    private static String extractMetadataTitle(@NonNull String latin) {
        Matcher m = TITLE_META_PATTERN.matcher(latin);
        if (m.find()) {
            String raw = m.group(1).trim();
            int colon = raw.indexOf(':');
            if (colon > 2) raw = raw.substring(0, colon).trim();
            raw = raw.replace("Roadmap", "").trim();
            if (!raw.isEmpty()) return raw;
        }
        return null;
    }

    @NonNull
    private static String resolveDefaultTitle(@Nullable String metaTitle, @Nullable String fallbackName) {
        if (metaTitle != null && !metaTitle.isEmpty()) {
            return metaTitle;
        }
        if (fallbackName != null && !fallbackName.trim().isEmpty()) {
            String clean = fallbackName.trim();
            int dot = clean.lastIndexOf('.');
            if (dot > 0) clean = clean.substring(0, dot);
            clean = clean.replace('_', ' ').replace('-', ' ').trim();
            if (!clean.isEmpty()) return clean;
        }
        return "Imported PDF Roadmap";
    }

    private static float[] mulMatrix(@NonNull float[] a, @NonNull float[] b) {
        return new float[]{
                a[0] * b[0] + a[2] * b[1],
                a[1] * b[0] + a[3] * b[1],
                a[0] * b[2] + a[2] * b[3],
                a[1] * b[2] + a[3] * b[3],
                a[0] * b[4] + a[2] * b[5] + a[4],
                a[1] * b[4] + a[3] * b[5] + a[5]
        };
    }

    private static float[] applyMatrix(@NonNull float[] m, float x, float y) {
        return new float[]{m[0] * x + m[2] * y + m[4], m[1] * x + m[3] * y + m[5]};
    }

    private static boolean isDelimiterOrSpace(char c) {
        return c <= ' ' || c == '(' || c == ')' || c == '<' || c == '>'
                || c == '[' || c == ']' || c == '/' || c == '%';
    }

    private static boolean isNumberStart(char c, @NonNull String s, int idx) {
        if (c >= '0' && c <= '9') return true;
        if ((c == '-' || c == '+') && idx + 1 < s.length()) {
            char next = s.charAt(idx + 1);
            return (next >= '0' && next <= '9') || next == '.';
        }
        return c == '.' && idx + 1 < s.length() && Character.isDigit(s.charAt(idx + 1));
    }

    private static float parseF(@NonNull String s) {
        try {
            return Float.parseFloat(s);
        } catch (NumberFormatException e) {
            return 0f;
        }
    }

    private static final class TextItem {
        final float x, y, fontSize;
        final String text;

        TextItem(float x, float y, float fontSize, String text) {
            this.x = x;
            this.y = y;
            this.fontSize = fontSize;
            this.text = text;
        }
    }

    private static final class ShapeRect {
        final float x1, y1, x2, y2, sx, sy, ex, ey, r, g, b;

        ShapeRect(float x1, float y1, float x2, float y2,
                  float sx, float sy, float ex, float ey,
                  float r, float g, float b) {
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
            this.sx = sx;
            this.sy = sy;
            this.ex = ex;
            this.ey = ey;
            this.r = r;
            this.g = g;
            this.b = b;
        }

        float width() { return x2 - x1; }
        float height() { return y2 - y1; }
        float cx() { return (x1 + x2) * 0.5f; }
        float cy() { return (y1 + y2) * 0.5f; }
    }

    private static final class ConnectorPath {
        final float x1, y1, x2, y2;

        ConnectorPath(float x1, float y1, float x2, float y2) {
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
        }
    }

    private static final class StrokeSeg {
        final float x1, y1, x2, y2, r, g, b;

        StrokeSeg(float x1, float y1, float x2, float y2, float r, float g, float b) {
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
            this.r = r;
            this.g = g;
            this.b = b;
        }
    }

    private static final class PriorityDot {
        final float x, y;
        final String priority;

        PriorityDot(float x, float y, String priority) {
            this.x = x;
            this.y = y;
            this.priority = priority;
        }
    }

    private static final class BoxNode {
        final ShapeRect rect;
        final String title;
        final String priority;
        boolean isMainSpine;
        final boolean isYellow;

        BoxNode(ShapeRect rect, String title, String priority, boolean isMainSpine, boolean isYellow) {
            this.rect = rect;
            this.title = title;
            this.priority = priority;
            this.isMainSpine = isMainSpine;
            this.isYellow = isYellow;
        }
    }

    private static final class PageParseResult {
        final List<TextItem> texts;
        final List<ShapeRect> rects;
        final List<StrokeSeg> strokes;

        PageParseResult(List<TextItem> texts, List<ShapeRect> rects, List<StrokeSeg> strokes) {
            this.texts = texts;
            this.rects = rects;
            this.strokes = strokes;
        }
    }
}

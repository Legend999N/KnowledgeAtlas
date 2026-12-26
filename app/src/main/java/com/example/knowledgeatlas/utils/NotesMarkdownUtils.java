package com.example.knowledgeatlas.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java parser for lightweight Markdown notes, interactive checklists, and resource link cards.
 */
public final class NotesMarkdownUtils {

    private static final Pattern CHECKLIST_PATTERN = Pattern.compile("^(\\s*[-*]\\s+)\\[([ xX])](\\s+.*)?$");
    private static final Pattern HEADING_PATTERN = Pattern.compile("^(#{1,3})\\s+(.+)$");
    private static final Pattern BULLET_PATTERN = Pattern.compile("^\\s*[-*•]\\s+(.+)$");
    private static final Pattern MARKDOWN_LINK_PATTERN = Pattern.compile("\\[([^\\]]+)]\\((https?://[^)\\s]+)\\)");
    private static final Pattern URL_PATTERN = Pattern.compile("(https?://[^\\s<>)\"]+)", Pattern.CASE_INSENSITIVE);

    private NotesMarkdownUtils() {}

    @NonNull
    public static List<NoteBlock> parseNotes(@Nullable String raw) {
        List<NoteBlock> blocks = new ArrayList<>();
        if (raw == null || raw.isEmpty()) {
            return blocks;
        }
        String[] lines = raw.split("\\r?\\n", -1);
        boolean inCodeBlock = false;
        StringBuilder codeBuffer = new StringBuilder();

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String trimmed = line.trim();

            if (trimmed.startsWith("```")) {
                if (inCodeBlock) {
                    blocks.add(NoteBlock.code(codeBuffer.toString(), i));
                    codeBuffer.setLength(0);
                    inCodeBlock = false;
                } else {
                    inCodeBlock = true;
                }
                continue;
            }
            if (inCodeBlock) {
                if (codeBuffer.length() > 0) codeBuffer.append('\n');
                codeBuffer.append(line);
                continue;
            }
            if (trimmed.isEmpty()) {
                blocks.add(NoteBlock.blank(i));
                continue;
            }

            Matcher checkMatcher = CHECKLIST_PATTERN.matcher(line);
            if (checkMatcher.matches()) {
                boolean checked = !" ".equals(checkMatcher.group(2));
                String text = checkMatcher.group(3) != null ? checkMatcher.group(3).trim() : "";
                blocks.add(NoteBlock.checklist(text, checked, i));
                continue;
            }

            Matcher headingMatcher = HEADING_PATTERN.matcher(trimmed);
            if (headingMatcher.matches()) {
                int level = headingMatcher.group(1).length();
                blocks.add(NoteBlock.heading(headingMatcher.group(2).trim(), level, i));
                continue;
            }

            Matcher bulletMatcher = BULLET_PATTERN.matcher(line);
            if (bulletMatcher.matches()) {
                blocks.add(NoteBlock.bullet(bulletMatcher.group(1).trim(), i));
                continue;
            }

            blocks.add(NoteBlock.paragraph(line, i));
        }

        if (inCodeBlock && codeBuffer.length() > 0) {
            blocks.add(NoteBlock.code(codeBuffer.toString(), lines.length - 1));
        }
        return blocks;
    }

    @NonNull
    public static String toggleChecklistItem(@NonNull String original, int lineIndex, boolean checked) {
        if (lineIndex < 0) return original;
        boolean usesCrlf = original.contains("\r\n");
        String newline = usesCrlf ? "\r\n" : "\n";
        String[] lines = original.split("\\r?\\n", -1);
        if (lineIndex >= lines.length) return original;

        Matcher matcher = CHECKLIST_PATTERN.matcher(lines[lineIndex]);
        if (!matcher.matches()) return original;

        String prefix = matcher.group(1);
        String suffix = matcher.group(3) != null ? matcher.group(3) : "";
        lines[lineIndex] = prefix + (checked ? "[x]" : "[ ]") + suffix;

        StringBuilder sb = new StringBuilder(original.length() + 4);
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) sb.append(newline);
            sb.append(lines[i]);
        }
        return sb.toString();
    }

    @NonNull
    public static ParsedResources parseResources(@Nullable String raw) {
        List<ResourceLink> links = new ArrayList<>();
        List<String> extraLines = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) {
            return new ParsedResources(links, extraLines);
        }

        String[] lines = raw.split("\\r?\\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;

            Matcher mdMatcher = MARKDOWN_LINK_PATTERN.matcher(trimmed);
            boolean foundAny = false;
            while (mdMatcher.find()) {
                String label = mdMatcher.group(1).trim();
                String url = stripTrailingPunctuation(mdMatcher.group(2).trim());
                links.add(new ResourceLink(label, url, extractDomain(url)));
                foundAny = true;
            }
            if (foundAny) continue;

            Matcher urlMatcher = URL_PATTERN.matcher(trimmed);
            if (urlMatcher.find()) {
                String url = stripTrailingPunctuation(urlMatcher.group(1));
                String beforeUrl = trimmed.substring(0, urlMatcher.start()).trim();
                beforeUrl = beforeUrl.replaceAll("[-:•]+$", "").trim();
                String domain = extractDomain(url);
                String title = !beforeUrl.isEmpty() ? beforeUrl : deriveTitleFromUrl(url, domain);
                links.add(new ResourceLink(title, url, domain));
            } else {
                extraLines.add(trimmed);
            }
        }
        return new ParsedResources(links, extraLines);
    }

    @NonNull
    public static String extractDomain(@NonNull String url) {
        try {
            URI uri = URI.create(url);
            String host = uri.getHost();
            if (host != null && !host.isEmpty()) {
                if (host.startsWith("www.")) {
                    host = host.substring(4);
                }
                return host.toUpperCase(Locale.ROOT);
            }
        } catch (IllegalArgumentException ignored) {
            // Fall through to simple fallback
        }
        return "LINK";
    }

    @NonNull
    private static String deriveTitleFromUrl(@NonNull String url, @NonNull String domain) {
        try {
            URI uri = URI.create(url);
            String path = uri.getPath();
            if (path != null && path.length() > 1) {
                String clean = path.replaceAll("/+$", "");
                int lastSlash = clean.lastIndexOf('/');
                String segment = lastSlash >= 0 ? clean.substring(lastSlash + 1) : clean;
                segment = segment.replace('-', ' ').replace('_', ' ').trim();
                if (!segment.isEmpty()) {
                    return segment.substring(0, 1).toUpperCase(Locale.ROOT) + segment.substring(1);
                }
            }
        } catch (IllegalArgumentException ignored) {
            // Fall through
        }
        return domain;
    }

    @NonNull
    private static String stripTrailingPunctuation(@NonNull String url) {
        String s = url;
        while (s.length() > 8 && (s.endsWith(".") || s.endsWith(",") || s.endsWith(";") || s.endsWith(":"))) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    public static final class NoteBlock {
        public enum Type { HEADING, CHECKLIST, BULLET, CODE_BLOCK, PARAGRAPH, BLANK }

        public final Type type;
        public final String text;
        public final int level;
        public final boolean checked;
        public final int lineIndex;

        private NoteBlock(Type type, String text, int level, boolean checked, int lineIndex) {
            this.type = type;
            this.text = text;
            this.level = level;
            this.checked = checked;
            this.lineIndex = lineIndex;
        }

        static NoteBlock heading(String text, int level, int lineIndex) {
            return new NoteBlock(Type.HEADING, text, level, false, lineIndex);
        }

        static NoteBlock checklist(String text, boolean checked, int lineIndex) {
            return new NoteBlock(Type.CHECKLIST, text, 0, checked, lineIndex);
        }

        static NoteBlock bullet(String text, int lineIndex) {
            return new NoteBlock(Type.BULLET, text, 0, false, lineIndex);
        }

        static NoteBlock code(String text, int lineIndex) {
            return new NoteBlock(Type.CODE_BLOCK, text, 0, false, lineIndex);
        }

        static NoteBlock paragraph(String text, int lineIndex) {
            return new NoteBlock(Type.PARAGRAPH, text, 0, false, lineIndex);
        }

        static NoteBlock blank(int lineIndex) {
            return new NoteBlock(Type.BLANK, "", 0, false, lineIndex);
        }
    }

    public static final class ResourceLink {
        public final String title;
        public final String url;
        public final String domain;

        public ResourceLink(@NonNull String title, @NonNull String url, @NonNull String domain) {
            this.title = title;
            this.url = url;
            this.domain = domain;
        }
    }

    public static final class ParsedResources {
        public final List<ResourceLink> links;
        public final List<String> extraLines;

        public ParsedResources(@NonNull List<ResourceLink> links, @NonNull List<String> extraLines) {
            this.links = links;
            this.extraLines = extraLines;
        }
    }
}

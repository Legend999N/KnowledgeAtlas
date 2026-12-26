package com.example.knowledgeatlas.utils;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

public final class AttachmentUtils {

    public static final String ATTACHMENTS_DIR_NAME = "attachments";
    private static final int BUFFER_SIZE = 8192;
    private static final int MAX_BASE_NAME_LENGTH = 80;
    private static final Pattern UUID_PREFIX_PATTERN = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}_(.+)$"
    );

    private AttachmentUtils() {}

    public static File getAttachmentsDir(@NonNull Context context) throws IOException {
        File dir = new File(context.getFilesDir(), ATTACHMENTS_DIR_NAME);
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Could not create attachments directory");
        }
        return dir;
    }

    public static String sanitizeFileName(@Nullable String rawName) {
        if (rawName == null) {
            return "attachment";
        }
        String name = rawName.trim();
        int slashIdx = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slashIdx != -1) {
            name = name.substring(slashIdx + 1);
        }
        name = name.replaceAll("[^A-Za-z0-9._-]", "_");
        while (name.contains("..")) {
            name = name.replace("..", "_");
        }
        name = name.replaceAll("^\\.+", "");
        if (name.isEmpty()) {
            return "attachment";
        }

        int dotIdx = name.lastIndexOf('.');
        if (dotIdx > 0 && dotIdx < name.length() - 1) {
            String base = name.substring(0, dotIdx);
            String ext = name.substring(dotIdx);
            if (base.length() > MAX_BASE_NAME_LENGTH) {
                base = base.substring(0, MAX_BASE_NAME_LENGTH);
            }
            return base + ext;
        }
        if (name.length() > MAX_BASE_NAME_LENGTH) {
            return name.substring(0, MAX_BASE_NAME_LENGTH);
        }
        return name;
    }

    public static File createUniqueAttachmentFile(@NonNull Context context, @Nullable String rawName)
            throws IOException {
        File dir = getAttachmentsDir(context);
        String uniqueName = UUID.randomUUID().toString() + "_" + sanitizeFileName(rawName);
        File target = new File(dir, uniqueName);
        if (!isInsideDirectory(target, dir)) {
            throw new SecurityException("Invalid attachment path");
        }
        return target;
    }

    public static File getUserProfilePhotoFile(@NonNull Context context, @NonNull String userId)
            throws IOException {
        String safeUid = userId.replaceAll("[^A-Za-z0-9_-]", "_");
        if (safeUid.isEmpty()) {
            safeUid = "default";
        }
        File filesDir = context.getFilesDir();
        File photoFile = new File(filesDir, "profile_" + safeUid + ".jpg");
        if (!isDirectChildOfDirectory(photoFile, filesDir)) {
            throw new SecurityException("Invalid profile photo path");
        }
        return photoFile;
    }

    @Nullable
    public static File getExistingUserProfilePhoto(@NonNull Context context, @Nullable String userId) {
        if (userId == null || userId.isEmpty()) {
            return null;
        }
        try {
            File file = getUserProfilePhotoFile(context, userId);
            return file.exists() && file.isFile() ? file : null;
        } catch (IOException | SecurityException e) {
            return null;
        }
    }

    public static void bindProfilePhoto(
            @NonNull Context context,
            @NonNull android.widget.ImageView imageView,
            @Nullable String userId,
            @Nullable Uri fallbackPhotoUri,
            int fallbackResId
    ) {
        File localPhoto = getExistingUserProfilePhoto(context, userId);
        if (localPhoto != null) {
            imageView.setImageURI(null);
            imageView.setImageURI(Uri.fromFile(localPhoto));
            return;
        }
        if (fallbackPhotoUri != null && "file".equals(fallbackPhotoUri.getScheme())) {
            String path = fallbackPhotoUri.getPath();
            if (path != null) {
                File legacyFile = new File(path);
                if (legacyFile.exists() && legacyFile.isFile()) {
                    try {
                        if (isDirectChildOfDirectory(legacyFile, context.getFilesDir())) {
                            imageView.setImageURI(null);
                            imageView.setImageURI(Uri.fromFile(legacyFile));
                            return;
                        }
                    } catch (IOException ignored) {
                        // Fall through to default resource
                    }
                }
            }
        }
        imageView.setImageResource(fallbackResId);
    }

    public static void deleteUnreferencedAttachments(
            @NonNull Context context,
            @NonNull List<String> candidatePaths,
            @Nullable List<String> otherStoredLocalFilesList
    ) {
        if (candidatePaths.isEmpty()) {
            return;
        }
        Set<String> stillReferenced = new HashSet<>();
        if (otherStoredLocalFilesList != null) {
            for (String stored : otherStoredLocalFilesList) {
                for (String refPath : decodeLocalFiles(stored)) {
                    stillReferenced.add(canonicalOrRaw(refPath));
                }
            }
        }
        for (String path : candidatePaths) {
            if (path == null || path.isEmpty()) {
                continue;
            }
            if (stillReferenced.contains(canonicalOrRaw(path))) {
                continue;
            }
            File shareable = resolveShareableFile(context, path);
            if (shareable != null) {
                //noinspection ResultOfMethodCallIgnored
                shareable.delete();
            }
        }
    }

    private static String canonicalOrRaw(@NonNull String path) {
        try {
            return new File(path).getCanonicalPath();
        } catch (IOException e) {
            return path;
        }
    }

    public static String getDisplayName(@NonNull File file) {
        String name = file.getName();
        java.util.regex.Matcher matcher = UUID_PREFIX_PATTERN.matcher(name);
        if (matcher.matches()) {
            return matcher.group(1);
        }
        return name;
    }

    @NonNull
    public static String getUserInitials(@Nullable String displayName, @Nullable String email) {
        String source = (displayName != null && !displayName.trim().isEmpty())
                ? displayName.trim()
                : (email != null ? email.trim() : "");
        if (source.isEmpty()) {
            return "KA";
        }
        String[] parts = source.split("[\\s._@-]+");
        StringBuilder sb = new StringBuilder(2);
        for (String p : parts) {
            if (!p.isEmpty()) {
                sb.append(Character.toUpperCase(p.charAt(0)));
                if (sb.length() == 2) {
                    break;
                }
            }
        }
        return sb.length() > 0 ? sb.toString() : "KA";
    }

    public static void copyUriToFile(
            @NonNull ContentResolver resolver,
            @NonNull Uri uri,
            @NonNull File destFile
    ) throws IOException {
        boolean succeeded = false;
        try (InputStream is = resolver.openInputStream(uri)) {
            if (is == null) {
                throw new IOException("Unable to open input stream");
            }
            try (FileOutputStream fos = new FileOutputStream(destFile)) {
                byte[] buffer = new byte[BUFFER_SIZE];
                int read;
                while ((read = is.read(buffer)) != -1) {
                    fos.write(buffer, 0, read);
                }
                fos.flush();
                succeeded = true;
            }
        } finally {
            if (!succeeded && destFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                destFile.delete();
            }
        }
    }

    public static String encodeLocalFiles(@NonNull List<String> paths) {
        JSONArray array = new JSONArray();
        for (String path : paths) {
            if (path != null && !path.isEmpty()) {
                array.put(path);
            }
        }
        return array.length() == 0 ? "" : array.toString();
    }

    public static List<String> decodeLocalFiles(@Nullable String stored) {
        List<String> result = new ArrayList<>();
        if (stored == null) {
            return result;
        }
        String trimmed = stored.trim();
        if (trimmed.isEmpty()) {
            return result;
        }
        if (trimmed.startsWith("[")) {
            try {
                JSONArray array = new JSONArray(trimmed);
                for (int i = 0; i < array.length(); i++) {
                    String path = array.optString(i, "");
                    if (!path.isEmpty()) {
                        result.add(path);
                    }
                }
                return result;
            } catch (JSONException ignored) {
                // Fall through to legacy delimiter parsing
            }
        }
        String[] parts = trimmed.split("\\|");
        for (String part : parts) {
            if (!part.isEmpty()) {
                result.add(part);
            }
        }
        return result;
    }

    @Nullable
    public static File resolveShareableFile(@NonNull Context context, @Nullable String path) {
        if (path == null || path.isEmpty()) {
            return null;
        }
        try {
            File attachmentsDir = getAttachmentsDir(context);
            File file = new File(path);
            if (!file.exists() || !file.isFile()) {
                return null;
            }
            if (!isInsideDirectory(file, attachmentsDir)) {
                return null;
            }
            return file.getCanonicalFile();
        } catch (IOException e) {
            return null;
        }
    }

    public static MigrationResult migrateLegacyAttachments(
            @NonNull Context context,
            @Nullable String storedLocalFiles,
            @Nullable Set<String> sharedLegacyPaths
    ) {
        List<String> decoded = decodeLocalFiles(storedLocalFiles);
        if (decoded.isEmpty()) {
            return new MigrationResult(decoded, false);
        }

        List<String> migrated = new ArrayList<>(decoded.size());
        boolean changed = storedLocalFiles != null && !storedLocalFiles.trim().startsWith("[");
        Set<String> protectedPaths = sharedLegacyPaths != null ? sharedLegacyPaths : Collections.emptySet();

        File filesDir = context.getFilesDir();
        for (String path : decoded) {
            try {
                File existing = new File(path);
                File attachmentsDir = getAttachmentsDir(context);
                if (existing.exists() && existing.isFile() && isInsideDirectory(existing, attachmentsDir)) {
                    String canonical = existing.getCanonicalPath();
                    migrated.add(canonical);
                    if (!path.equals(canonical)) {
                        changed = true;
                    }
                    continue;
                }
                if (existing.exists()
                        && existing.isFile()
                        && isDirectChildOfDirectory(existing, filesDir)
                        && !existing.getName().startsWith("profile_")) {
                    String canonicalOld = existing.getCanonicalPath();
                    File target = createUniqueAttachmentFile(context, existing.getName());
                    copyFile(existing, target);
                    if (!protectedPaths.contains(path) && !protectedPaths.contains(canonicalOld)) {
                        //noinspection ResultOfMethodCallIgnored
                        existing.delete();
                    }
                    migrated.add(target.getCanonicalPath());
                    changed = true;
                    continue;
                }
                migrated.add(path);
            } catch (IOException e) {
                migrated.add(path);
            }
        }
        return new MigrationResult(migrated, changed);
    }

    private static void copyFile(@NonNull File source, @NonNull File dest) throws IOException {
        boolean succeeded = false;
        try (InputStream is = new FileInputStream(source);
             FileOutputStream fos = new FileOutputStream(dest)) {
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;
            while ((read = is.read(buffer)) != -1) {
                fos.write(buffer, 0, read);
            }
            fos.flush();
            succeeded = true;
        } finally {
            if (!succeeded && dest.exists()) {
                //noinspection ResultOfMethodCallIgnored
                dest.delete();
            }
        }
    }

    public static boolean isInsideDirectory(@NonNull File file, @NonNull File dir) throws IOException {
        String dirPath = dir.getCanonicalPath();
        String filePath = file.getCanonicalPath();
        String prefix = dirPath.endsWith(File.separator) ? dirPath : dirPath + File.separator;
        return filePath.startsWith(prefix);
    }

    public static boolean isDirectChildOfDirectory(@NonNull File file, @NonNull File dir) throws IOException {
        File canonicalParent = file.getCanonicalFile().getParentFile();
        return canonicalParent != null && canonicalParent.getCanonicalPath().equals(dir.getCanonicalPath());
    }

    public static final class MigrationResult {
        public final List<String> paths;
        public final boolean changed;

        MigrationResult(@NonNull List<String> paths, boolean changed) {
            this.paths = paths;
            this.changed = changed;
        }
    }
}

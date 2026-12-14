package com.termux.shared.file;

import androidx.annotation.Nullable;

import com.termux.shared.data.DataUtils;

import java.io.File;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Pure path and file-name helpers extracted from {@link FileUtils}. These operate on path strings
 * only (with the exception of {@link #getCanonicalPath} and {@link #isPathInDirPaths}, which resolve
 * through {@link File#getCanonicalPath()}); the filesystem-mutating operations stay on
 * {@link FileUtils}.
 */
final class FilePaths {

    private FilePaths() {
    }

    /**
     * Get the canonical path for {@code path}.
     *
     * If an exception is raised to get the canonical path, then absolute path is returned. The
     * fallback is only meant for display, logging and non-security callers: it is identical to the
     * input, so it has not been resolved. Callers that use the result for a containment check must
     * use {@link #getCanonicalPathOrNull(String, String)} instead and treat {@code null} as "not
     * contained".
     *
     * @param path The {@code path} to convert.
     * @param prefixForNonAbsolutePath Optional prefix path to prefix before non-absolute paths. This
     *                                 can be set to {@code null} if non-absolute paths should
     *                                 be prefixed with "/". The call to {@link File#getCanonicalPath()}
     *                                 will automatically do this anyways.
     * @return Returns the {@code canonical path}.
     */
    public static String getCanonicalPath(String path, final String prefixForNonAbsolutePath) {
        String canonicalPath = getCanonicalPathOrNull(path, prefixForNonAbsolutePath);
        if (canonicalPath != null) return canonicalPath;

        return getAbsolutePath(path, prefixForNonAbsolutePath);
    }

    /**
     * Get the canonical path for {@code path}, or {@code null} if it cannot be resolved.
     *
     * Unlike {@link #getCanonicalPath(String, String)} this never falls back to an unresolved path,
     * so containment checks fail closed when the canonical form is unavailable.
     *
     * @param path The {@code path} to convert.
     * @param prefixForNonAbsolutePath Optional prefix path to prefix before non-absolute paths.
     * @return Returns the {@code canonical path}, or {@code null} if it could not be resolved.
     */
    static String getCanonicalPathOrNull(String path, final String prefixForNonAbsolutePath) {
        if (path == null) return null;

        try {
            return new File(getAbsolutePath(path, prefixForNonAbsolutePath)).getCanonicalPath();
        } catch (Exception e) {
        }

        return null;
    }

    /**
     * Get the absolute form of {@code path} without resolving it, applying
     * {@code prefixForNonAbsolutePath} to non-absolute paths.
     */
    private static String getAbsolutePath(String path, final String prefixForNonAbsolutePath) {
        if (path == null) path = "";

        // If path is already an absolute path
        if (path.startsWith("/")) return path;

        if (prefixForNonAbsolutePath != null)
            return prefixForNonAbsolutePath + "/" + path;
        else
            return "/" + path;
    }

    /**
     * Removes one or more forward slashes "//" with single slash "/"
     * Removes "./"
     * Removes trailing forward slash "/"
     *
     * @param path The {@code path} to convert.
     * @return Returns the {@code normalized path}.
     */
    @Nullable
    public static String normalizePath(String path) {
        if (path == null) return null;

        path = path.replaceAll("/+", "/");
        // Only strip a "./" that starts a segment. A blanket replace would also eat the tail of
        // "..", so "../../etc/passwd" became "..etc/passwd".
        path = path.replaceAll("(^|/)\\./", "$1");

        if (path.endsWith("/")) {
            path = path.replaceAll("/+$", "");
        }

        return path;
    }

    /**
     * Convert special characters `\/:*?"<>|` to underscore.
     *
     * @param fileName The name to sanitize.
     * @param sanitizeWhitespaces If set to {@code true}, then white space characters ` \t\n` will be
     *                            converted.
     * @param toLower If set to {@code true}, then file name will be converted to lower case.
     * @return Returns the {@code sanitized name}.
     */
    public static String sanitizeFileName(String fileName, boolean sanitizeWhitespaces, boolean toLower) {
        if (fileName == null) return null;

        if (sanitizeWhitespaces)
            fileName = fileName.replaceAll("[\\\\/:*?\"<>| \t\n]", "_");
        else
            fileName = fileName.replaceAll("[\\\\/:*?\"<>|]", "_");

        if (toLower)
            return fileName.toLowerCase(Locale.ROOT);
        else
            return fileName;
    }

    /**
     * Determines whether path is in {@code dirPath}. Both the {@code path} and the {@code dirPath}
     * are canonicalized before comparing, and a path that cannot be canonicalized is reported as
     * not contained.
     *
     * @param path The {@code path} to check.
     * @param dirPath The {@code directory path} to check in.
     * @param ensureUnder If set to {@code true}, then it will be ensured that {@code path} is
     *                    under the directory and does not equal it.
     * @return Returns {@code true} if path in {@code dirPath}, otherwise returns {@code false}.
     */
    public static boolean isPathInDirPath(String path, final String dirPath, final boolean ensureUnder) {
        return isPathInDirPaths(path, Collections.singletonList(dirPath), ensureUnder);
    }

    /**
     * Determines whether path is in one of the {@code dirPaths}. Both the {@code path} and the
     * {@code dirPaths} are canonicalized before comparing, and a path that cannot be canonicalized
     * is reported as not contained.
     *
     * @param path The {@code path} to check.
     * @param dirPaths The {@code directory paths} to check in.
     * @param ensureUnder If set to {@code true}, then it will be ensured that {@code path} is
     *                    under the directories and does not equal it.
     * @return Returns {@code true} if path in {@code dirPaths}, otherwise returns {@code false}.
     */
    public static boolean isPathInDirPaths(String path, final List<String> dirPaths, final boolean ensureUnder) {
        if (path == null || path.isEmpty() || dirPaths == null || dirPaths.size() < 1) return false;

        String canonicalPath = getCanonicalPathOrNull(path, null);
        if (canonicalPath == null) return false;

        for (String dirPath : dirPaths) {
            // An empty directory path canonicalizes to "/", normalizes to "" and then matches every
            // absolute path through startsWith(""), so it must be skipped like a null entry.
            if (dirPath == null || dirPath.isEmpty()) continue;

            String canonicalDirPath = getCanonicalPathOrNull(dirPath, null);
            if (canonicalDirPath == null) continue;

            String normalizedDirPath = normalizePath(canonicalDirPath);
            if (normalizedDirPath == null) continue;

            if (isPathContainedInDirPath(canonicalPath, normalizedDirPath, ensureUnder)) return true;
        }

        return false;
    }

    /**
     * Determines whether the canonical {@code path} is the canonical {@code dirPath} or is under
     * it. A sibling whose name merely starts with the directory name is not contained, because the
     * separator is part of the prefix. An unavailable canonical path is never contained.
     *
     * @param path The canonical {@code path} to check, or {@code null} if it is unavailable.
     * @param dirPath The canonical {@code directory path} to check in, or {@code null}.
     * @param ensureUnder If set to {@code true}, then it will be ensured that {@code path} is
     *                    under the directory and does not equal it.
     * @return Returns {@code true} if path in {@code dirPath}, otherwise returns {@code false}.
     */
    static boolean isPathContainedInDirPath(final String path, final String dirPath, final boolean ensureUnder) {
        if (path == null || dirPath == null) return false;

        if (path.equals(dirPath)) return !ensureUnder;

        return path.startsWith(dirPath + File.separator);
    }

    /**
     * Get file dirname for file at {@code filePath}.
     *
     * @param filePath The {@code path} for file.
     * @return Returns the file dirname if not {@code null}.
     */
    public static String getFileDirname(String filePath) {
        if (DataUtils.isNullOrEmpty(filePath)) return null;
        int lastSlash = filePath.lastIndexOf('/');
        return (lastSlash == -1) ? null : filePath.substring(0, lastSlash);
    }

    /**
     * Get file basename for file at {@code filePath}.
     *
     * @param filePath The {@code path} for file.
     * @return Returns the file basename if not {@code null}.
     */
    public static String getFileBasename(String filePath) {
        if (DataUtils.isNullOrEmpty(filePath)) return null;
        int lastSlash = filePath.lastIndexOf('/');
        return (lastSlash == -1) ? filePath : filePath.substring(lastSlash + 1);
    }

    /**
     * Get file basename for file at {@code filePath} without extension.
     *
     * @param filePath The {@code path} for file.
     * @return Returns the file basename without extension if not {@code null}.
     */
    public static String getFileBasenameWithoutExtension(String filePath) {
        String fileBasename = getFileBasename(filePath);
        if (DataUtils.isNullOrEmpty(fileBasename)) return null;
        int lastDot = fileBasename.lastIndexOf('.');
        return (lastDot == -1) ? fileBasename : fileBasename.substring(0, lastDot);
    }
}

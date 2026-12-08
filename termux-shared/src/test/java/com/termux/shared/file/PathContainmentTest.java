package com.termux.shared.file;

import static java.util.Collections.singletonList;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;

/**
 * JVM tests for the path containment helpers. A path whose canonical form cannot be resolved must
 * never be reported as contained, since the caller uses the result as a security check.
 */
public class PathContainmentTest {

    /** Directory used as the containment root by the tests. */
    private static final String DIR = "/a/files";

    @Test
    public void prefixSiblingIsNotContained() {
        assertFalse(FileUtils.isDirectChildPath(DIR, "/a/files-x"));
        assertFalse(FileUtils.isDirectChildPath(DIR, "/a/files-x/child"));
        assertFalse(FileUtils.isPathInDirPath("/a/files-x", DIR, false));
        assertFalse(FileUtils.isPathInDirPath("/a/files-x", DIR, true));
        assertFalse(FileUtils.isPathInDirPaths("/a/files-x", singletonList(DIR), false));
    }

    @Test
    public void equalPathIsContained() {
        assertTrue(FileUtils.isPathInDirPath(DIR, DIR, false));
        assertTrue(FileUtils.isPathInDirPaths(DIR, singletonList(DIR), false));
        // An equal path is inside the directory but is not a direct child of it.
        assertFalse(FileUtils.isPathInDirPath(DIR, DIR, true));
        assertFalse(FileUtils.isDirectChildPath(DIR, DIR));
    }

    @Test
    public void childPathIsContained() {
        assertTrue(FileUtils.isDirectChildPath(DIR, DIR + "/file"));
        assertTrue(FileUtils.isDirectChildPath(DIR + "/", DIR + "/file"));
        assertTrue(FileUtils.isPathInDirPath(DIR + "/file", DIR, true));
        assertTrue(FileUtils.isPathInDirPath(DIR + "/sub/file", DIR, true));
    }

    @Test
    public void trailingSeparatorOnDirectoryStillContainsChild() {
        assertTrue(FileUtils.isDirectChildPath(DIR + File.separator, DIR + "/file"));
    }

    @Test
    public void unresolvablePathIsNotContained() {
        // A NUL byte makes the JDK canonicalization throw, which is the only canonicalization
        // failure a plain JVM test can provoke.
        String unresolvable = DIR + "/bad\u0000path";
        try {
            new File(unresolvable).getCanonicalPath();
        } catch (IOException e) {
            // Expected: the canonical form of this path is unavailable.
        }

        // The public helper keeps its signature and still falls back to the unresolved path for
        // display callers.
        assertEquals(unresolvable, FileUtils.getCanonicalPath(unresolvable, null));

        // Containment, in contrast, must fail closed for both the path and the directory side.
        assertFalse(FileUtils.isDirectChildPath(DIR, unresolvable));
        assertFalse(FileUtils.isPathInDirPath(unresolvable, DIR, false));
        assertFalse(FileUtils.isPathInDirPath(unresolvable, DIR, true));
        assertFalse(FileUtils.isPathInDirPath(DIR + "/file", unresolvable, false));
        assertFalse(FileUtils.isDirectChildPath(unresolvable, DIR + "/file"));
    }

    @Test
    public void nullDirPathIsNotContained() {
        // A null directory used to canonicalize to "/", normalize to "" and then match every
        // absolute path through startsWith(""). It must now be rejected.
        assertFalse(FileUtils.isPathInDirPath("/etc/passwd", null, true));
        assertFalse(FileUtils.isPathInDirPath("/etc/passwd", null, false));
        assertFalse(FilePaths.isPathInDirPath("/etc/passwd", null, true));
    }

    @Test
    public void emptyDirPathIsNotContained() {
        // An empty directory canonicalizes to "/", normalizes to "" and then matches every absolute
        // path through startsWith(""). It must now be rejected like a null directory.
        assertFalse(FileUtils.isPathInDirPath("/etc/passwd", "", true));
        assertFalse(FileUtils.isPathInDirPath("/etc/passwd", "", false));
        assertFalse(FilePaths.isPathInDirPath("/etc/passwd", "", true));
        assertFalse(FileUtils.isPathInDirPaths("/etc/passwd", Arrays.asList(""), true));
    }

    @Test
    public void nullPathIsNotContained() {
        assertFalse(FileUtils.isPathInDirPath(null, "/a", true));
        assertFalse(FileUtils.isPathInDirPath(null, "/a", false));
        assertFalse(FilePaths.isPathInDirPath(null, "/a", true));
    }

    @Test
    public void nullElementInDirPathsIsSkipped() {
        // The non-null entry still matches.
        assertTrue(FilePaths.isPathInDirPaths("/a/b", Arrays.asList(null, "/a"), true));
        // Without a usable entry nothing is contained.
        assertFalse(FilePaths.isPathInDirPaths("/etc/passwd", Arrays.asList((String) null), true));
        assertFalse(FilePaths.isPathInDirPaths("/etc/passwd", Arrays.asList((String) null), false));
    }

    @Test
    public void nullEntryInPublicDirPathsIsSkipped() {
        assertTrue(FileUtils.isPathInDirPaths("/a/b", Arrays.asList(null, "/a"), true));
        assertFalse(FileUtils.isPathInDirPaths("/etc/passwd", Arrays.asList((String) null), true));
    }
}

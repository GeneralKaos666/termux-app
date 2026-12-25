package com.termux.shared.file;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.termux.shared.file.filesystem.FileType;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/** JVM tests for the pure path helpers in {@link FileUtils}. */
public class FileUtilsTest {

    @Test
    public void testGetFileBasename() {
        assertNull(FileUtils.getFileBasename(null));
        assertNull(FileUtils.getFileBasename(""));
        assertEquals("file.txt", FileUtils.getFileBasename("file.txt"));
        assertEquals("file.txt", FileUtils.getFileBasename("/data/data/com.termux/file.txt"));
        assertEquals("file.txt", FileUtils.getFileBasename("dir/sub/file.txt"));
        assertEquals("dir", FileUtils.getFileBasename("/data/dir"));
        assertEquals("", FileUtils.getFileBasename("/data/data/com.termux/"));
    }

    @Test
    public void testGetFileDirname() {
        assertNull(FileUtils.getFileDirname(null));
        assertNull(FileUtils.getFileDirname(""));
        assertNull(FileUtils.getFileDirname("file.txt"));
        assertEquals("/data/data/com.termux", FileUtils.getFileDirname("/data/data/com.termux/file.txt"));
        assertEquals("/data/data/com.termux", FileUtils.getFileDirname("/data/data/com.termux/"));
    }

    @Test
    public void testGetFileBasenameWithoutExtension() {
        assertNull(FileUtils.getFileBasenameWithoutExtension(null));
        assertNull(FileUtils.getFileBasenameWithoutExtension(""));
        assertEquals("file", FileUtils.getFileBasenameWithoutExtension("file.txt"));
        assertEquals("file", FileUtils.getFileBasenameWithoutExtension("/path/file.txt"));
        assertEquals("file", FileUtils.getFileBasenameWithoutExtension("file"));
        assertEquals("file.tar", FileUtils.getFileBasenameWithoutExtension("file.tar.gz"));
    }

    @Test
    public void testIsDirectChildPath() throws IOException {
        File dir = Files.createTempDirectory("direct-child").toFile();
        assertTrue(FileUtils.isDirectChildPath(dir.getAbsolutePath(), new File(dir, "a.bin").getAbsolutePath()));
        assertFalse(FileUtils.isDirectChildPath(dir.getAbsolutePath(),
            new File(dir, "../escape.bin").getAbsolutePath()));
        assertFalse(FileUtils.isDirectChildPath(dir.getAbsolutePath(),
            new File(dir.getAbsolutePath() + "2", "a.bin").getAbsolutePath()));
        assertFalse(FileUtils.isDirectChildPath(dir.getAbsolutePath(), dir.getAbsolutePath()));
        assertFalse(FileUtils.isDirectChildPath(null, dir.getAbsolutePath()));
        assertFalse(FileUtils.isDirectChildPath(dir.getAbsolutePath(), null));
    }

    @Test
    public void testCollectFilesOlderThanSkipsDirectorySymlinks() throws Exception {
        File root = Files.createTempDirectory("old-files").toFile();
        File outside = Files.createTempDirectory("outside").toFile();
        File victim = new File(outside, "keep.txt");
        assertTrue(victim.createNewFile());
        assertTrue(victim.setLastModified(0));
        File mine = new File(root, "mine.txt");
        assertTrue(mine.createNewFile());
        assertTrue(mine.setLastModified(0));
        File sub = new File(root, "sub");
        assertTrue(sub.mkdir());
        File nested = new File(sub, "nested.txt");
        assertTrue(nested.createNewFile());
        assertTrue(nested.setLastModified(0));
        Files.createSymbolicLink(new File(root, "link").toPath(), outside.toPath());

        List<File> collected = new ArrayList<>();
        FileUtils.setFileTypeResolverForTests((path, followLinks) -> new JvmSymlinkOperations().getFileType(path));
        try {
            FileUtils.collectFilesOlderThan(root, System.currentTimeMillis(), file -> file.isDirectory(), collected);
        } finally {
            FileUtils.setFileTypeResolverForTests(null);
        }

        assertTrue(collected.contains(mine));
        assertTrue(collected.contains(nested));
        assertFalse("a file reached through a symlink must not be collected", collected.contains(victim));
        for (File file : collected)
            assertFalse(file.getAbsolutePath(), file.getAbsolutePath().startsWith(new File(root, "link").getAbsolutePath()));
    }

    @Test
    public void testCollectFilesOlderThanSkipsSymlinkToDirectChildDirectory() throws Exception {
        File root = Files.createTempDirectory("old-files-inner-symlink").toFile();
        File sub = new File(root, "sub");
        assertTrue(sub.mkdir());
        File nested = new File(sub, "nested.txt");
        assertTrue(nested.createNewFile());
        assertTrue(nested.setLastModified(0));
        Files.createSymbolicLink(new File(root, "link").toPath(), sub.toPath());

        List<File> collected = new ArrayList<>();
        FileUtils.setFileTypeResolverForTests((path, followLinks) -> new JvmSymlinkOperations().getFileType(path));
        try {
            FileUtils.collectFilesOlderThan(root, System.currentTimeMillis(), file -> file.isDirectory(), collected);
        } finally {
            FileUtils.setFileTypeResolverForTests(null);
        }

        assertEquals(1, collected.size());
        assertEquals("a symlink to a direct child must not duplicate or recurse into the target", nested, collected.get(0));
    }

    /**
     * {@link FileUtils.SymlinkOperations} backed by {@link Files}. The library main code cannot use
     * {@code java.nio.file} because it is unavailable below Android 8, but a JVM test can.
     */
    private static final class JvmSymlinkOperations implements FileUtils.SymlinkOperations {

        @Override
        public FileType getFileType(String path) {
            Path filePath = Paths.get(path);
            if (Files.isSymbolicLink(filePath)) return FileType.SYMLINK;
            if (Files.isDirectory(filePath, LinkOption.NOFOLLOW_LINKS)) return FileType.DIRECTORY;
            if (Files.isRegularFile(filePath, LinkOption.NOFOLLOW_LINKS)) return FileType.REGULAR;
            return FileType.NO_EXIST;
        }

        @Override
        public String readlink(String path) throws IOException {
            return Files.readSymbolicLink(Paths.get(path)).toString();
        }

        @Override
        public void createSymlink(String target, String linkPath) throws IOException {
            Files.createSymbolicLink(Paths.get(linkPath), Paths.get(target));
        }
    }

    @Test
    public void copyDirectoryDoesNotFollowSymlinkCycles() throws IOException {
        File source = Files.createTempDirectory("copy-cycle-source").toFile();
        File nested = new File(source, "nested");
        assertTrue(nested.mkdir());
        write(new File(nested, "file.txt"), "content");
        // A link back to the directory that contains it: following it would never terminate.
        Files.createSymbolicLink(new File(source, "loop").toPath(), Paths.get("."));

        File destination = Files.createTempDirectory("copy-cycle-destination").toFile();
        FileUtils.copyDirectory(source, destination, true, new JvmSymlinkOperations());

        assertEquals("content", read(new File(destination, "nested/file.txt")));
        Path copiedLoop = new File(destination, "loop").toPath();
        assertTrue("the loop must be recreated as a link, not followed", Files.isSymbolicLink(copiedLoop));
        assertEquals(Paths.get("."), Files.readSymbolicLink(copiedLoop));
        // The link points at the destination itself, so `loop/nested` legitimately resolves through
        // the copied directory; what must not happen is a second, followed copy of the tree.
        String[] copied = destination.list();
        assertEquals("only the directory and the recreated link are copied", 2, copied == null ? -1 : copied.length);
    }

    @Test
    public void copyDirectoryRecreatesSymlinks() throws IOException {
        File source = Files.createTempDirectory("copy-symlink-source").toFile();
        write(new File(source, "real.txt"), "payload");
        Files.createSymbolicLink(new File(source, "link.txt").toPath(), Paths.get("real.txt"));

        File destination = Files.createTempDirectory("copy-symlink-destination").toFile();
        FileUtils.copyDirectory(source, destination, true, new JvmSymlinkOperations());

        Path copiedLink = new File(destination, "link.txt").toPath();
        assertTrue("a link to a file must stay a link", Files.isSymbolicLink(copiedLink));
        assertEquals(Paths.get("real.txt"), Files.readSymbolicLink(copiedLink));
        assertEquals("payload", read(new File(destination, "real.txt")));
    }

    @Test
    public void ignoredDirectoryContentsDoNotCountAsNonIgnoredFiles() throws IOException {
        File root = Files.createTempDirectory("ignored-dir-root").toFile();
        File ignored = new File(root, "tmp");
        assertTrue(ignored.mkdir());
        write(new File(ignored, "leftover.txt"), "payload");

        List<String> ignoredPaths = new ArrayList<>();
        ignoredPaths.add(ignored.getAbsolutePath());

        assertFalse("contents of an ignored directory are ignored with it",
            FileUtils.nonIgnoredSubFileExists(root.listFiles(), ignoredPaths));

        write(new File(root, "real.txt"), "payload");
        assertTrue("an unrelated file still makes the directory non-empty",
            FileUtils.nonIgnoredSubFileExists(root.listFiles(), ignoredPaths));
    }

    private static void write(File file, String data) throws IOException {
        Files.write(file.toPath(), data.getBytes(StandardCharsets.UTF_8));
    }

    private static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }
    @Test
    public void shorteningANullErrorIsNull() {
        assertNull(FileUtils.getShortFileUtilsError(null));
    }

}

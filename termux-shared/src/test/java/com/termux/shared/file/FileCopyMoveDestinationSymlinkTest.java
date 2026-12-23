package com.termux.shared.file;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.termux.shared.file.filesystem.FileType;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Tests that directory copies never write through destination symlinks. */
public class FileCopyMoveDestinationSymlinkTest {

    @Test
    public void copyDirectoryReplacesDestinationFileSymlinkWithoutTouchingTarget() throws IOException {
        File source = Files.createTempDirectory("copy-dest-symlink-source").toFile();
        write(new File(source, "a.txt"), "safe");

        File victimDir = Files.createTempDirectory("copy-dest-symlink-victim").toFile();
        File victim = new File(victimDir, "victim.txt");
        write(victim, "keep");

        File destination = Files.createTempDirectory("copy-dest-symlink-destination").toFile();
        File destinationFile = new File(destination, "a.txt");
        Files.createSymbolicLink(destinationFile.toPath(), victim.toPath());

        FileCopyMove.copyDirectory(source, destination, true, new JvmSymlinkOperations());

        assertEquals("keep", read(victim));
        Path copied = destinationFile.toPath();
        assertFalse("the destination must be a regular file, not a symlink",
            Files.isSymbolicLink(copied));
        assertTrue("the destination must be a regular file", Files.isRegularFile(copied, LinkOption.NOFOLLOW_LINKS));
        assertEquals("safe", read(destinationFile));
    }

    @Test
    public void copyDirectoryRejectsDestinationDirectorySymlinkWithoutTouchingTarget() throws IOException {
        File source = Files.createTempDirectory("copy-dest-dir-symlink-source").toFile();
        File sourceSub = new File(source, "sub");
        assertTrue(sourceSub.mkdir());
        write(new File(sourceSub, "a.txt"), "safe");

        File victimDir = Files.createTempDirectory("copy-dest-dir-symlink-victim").toFile();
        File destination = Files.createTempDirectory("copy-dest-dir-symlink-destination").toFile();
        File destinationSub = new File(destination, "sub");
        Files.createSymbolicLink(destinationSub.toPath(), victimDir.toPath());

        assertThrows(IOException.class,
            () -> FileCopyMove.copyDirectory(source, destination, true, new JvmSymlinkOperations()));

        assertEquals("the symlink target directory must stay empty",
            0, victimDir.list().length);
        assertTrue("the destination symlink must not be replaced by this rejected copy",
            Files.isSymbolicLink(destinationSub.toPath()));
        assertFalse(new File(victimDir, "a.txt").exists());
    }

    private static void write(File file, String data) throws IOException {
        Files.write(file.toPath(), data.getBytes(StandardCharsets.UTF_8));
    }

    private static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    private static final class JvmSymlinkOperations implements FileCopyMove.SymlinkOperations {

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
}

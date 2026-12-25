package com.termux.shared.file;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.termux.shared.errors.Error;
import com.termux.shared.file.filesystem.FileType;

import org.junit.Assume;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Tests that failed regular-file copies preserve an existing destination. */
public class FileCopyMoveAtomicReplaceTest {

    @Test
    public void copyFailureKeepsExistingDestination() throws IOException {
        File dir = Files.createTempDirectory("copy-atomic-replace").toFile();
        File source = new File(dir, "source.txt");
        File destination = new File(dir, "destination.txt");
        Files.write(source.toPath(), "new".getBytes(StandardCharsets.UTF_8));
        Files.write(destination.toPath(), "old".getBytes(StandardCharsets.UTF_8));

        try {
            FileUtils.setFileTypeResolverForTests(FileCopyMoveAtomicReplaceTest::resolveFileType);

            Assume.assumeTrue("filesystem does not support file permissions",
                source.setReadable(false, false));
            Assume.assumeFalse("filesystem ignores file permissions", source.canRead());

            Error error = FileCopyMove.copyRegularFile("test", source.getPath(),
                destination.getPath(), false);

            assertNotNull("a copy of an unreadable source must fail", error);
            assertTrue("destination must still exist after failed copy", destination.isFile());
            assertEquals("old", new String(Files.readAllBytes(destination.toPath()),
                StandardCharsets.UTF_8));
        } finally {
            FileUtils.setFileTypeResolverForTests(null);
            source.setReadable(true, false);
            Files.deleteIfExists(source.toPath());
            Files.deleteIfExists(destination.toPath());
            Files.deleteIfExists(dir.toPath());
        }
    }

    private static FileType resolveFileType(String path, boolean followLinks) {
        if (path == null || path.isEmpty()) return FileType.NO_EXIST;
        try {
            Path filePath = Paths.get(path);
            if (!followLinks && Files.isSymbolicLink(filePath)) return FileType.SYMLINK;
            LinkOption[] options = followLinks
                ? new LinkOption[0]
                : new LinkOption[] { LinkOption.NOFOLLOW_LINKS };
            if (Files.isDirectory(filePath, options)) return FileType.DIRECTORY;
            if (Files.isRegularFile(filePath, options)) return FileType.REGULAR;
            return FileType.NO_EXIST;
        } catch (Exception e) {
            return FileType.NO_EXIST;
        }
    }
}

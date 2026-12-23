package com.termux.shared.file;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.termux.shared.errors.Error;
import com.termux.shared.file.filesystem.FileType;

import org.apache.commons.io.filefilter.IOFileFilter;
import org.apache.commons.io.filefilter.TrueFileFilter;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;

/** Pins the legacy {@code IOFileFilter} binary signature of the file deletion helper. */
public class FileUtilsBinaryCompatibilityTest {

    @Test
    public void oldIOFileFilterOverloadExistsAndDeletesOldFiles() throws Exception {
        Method method = FileUtils.class.getMethod("deleteFilesOlderThanXDays",
            String.class, String.class, IOFileFilter.class, int.class, boolean.class, int.class);
        assertNotNull(method);
        assertTrue(Modifier.isPublic(method.getModifiers()));
        assertTrue(Modifier.isStatic(method.getModifiers()));
        assertTrue(method.isAnnotationPresent(Deprecated.class));

        File dir = Files.createTempDirectory("delete-older-than").toFile();
        File oldFile = new File(dir, "old.txt");
        File freshFile = new File(dir, "fresh.txt");
        FileUtils.setFileTypeResolverForTests((path, followLinks) -> {
            if (path == null || path.isEmpty()) return FileType.NO_EXIST;
            try {
                java.nio.file.Path filePath = java.nio.file.Paths.get(path);
                java.nio.file.LinkOption[] options = followLinks
                    ? new java.nio.file.LinkOption[0]
                    : new java.nio.file.LinkOption[] { java.nio.file.LinkOption.NOFOLLOW_LINKS };
                if (!followLinks && Files.isSymbolicLink(filePath)) return FileType.SYMLINK;
                if (Files.isDirectory(filePath, options)) return FileType.DIRECTORY;
                if (Files.isRegularFile(filePath, options)) return FileType.REGULAR;
                return FileType.NO_EXIST;
            } catch (Exception e) {
                return FileType.NO_EXIST;
            }
        });
        try {
            assertTrue(oldFile.createNewFile());
            assertTrue(freshFile.createNewFile());
            long now = System.currentTimeMillis();
            assertTrue(oldFile.setLastModified(now - 10L * 24 * 60 * 60 * 1000));
            assertTrue(freshFile.setLastModified(now));

            Object result;
            try {
                result = method.invoke(null, "compat-test", dir.getAbsolutePath(),
                    TrueFileFilter.INSTANCE, 5, false, FileType.REGULAR.getValue());
            } catch (InvocationTargetException e) {
                Throwable cause = e.getCause();
                if (cause instanceof Exception) throw (Exception) cause;
                if (cause instanceof java.lang.Error) throw (java.lang.Error) cause;
                throw e;
            }

            assertNull((Error) result);
            assertFalse("old file should be deleted", oldFile.exists());
            assertTrue("fresh file should remain", freshFile.exists());
        } finally {
            FileUtils.setFileTypeResolverForTests(null);
            Files.deleteIfExists(oldFile.toPath());
            Files.deleteIfExists(freshFile.toPath());
            Files.deleteIfExists(dir.toPath());
        }
    }
}

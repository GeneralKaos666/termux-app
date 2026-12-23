package com.termux.shared.termux.shell;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.termux.shared.errors.Error;
import com.termux.shared.file.FileUtils;
import com.termux.shared.file.filesystem.FileType;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;

/** JVM tests for TMPDIR retention semantics. */
public class TermuxShellUtilsTmpDirTest {

    private File tmpDir;
    private File oldFile;
    private File freshFile;

    @Before
    public void setUp() throws Exception {
        installFileTypeResolver();
        tmpDir = Files.createTempDirectory("tmpdir-retention").toFile();
        oldFile = new File(tmpDir, "old.txt");
        freshFile = new File(tmpDir, "fresh.txt");
        assertTrue(oldFile.createNewFile());
        assertTrue(freshFile.createNewFile());
        long now = System.currentTimeMillis();
        assertTrue(oldFile.setLastModified(now - 10L * 24 * 60 * 60 * 1000));
        assertTrue(freshFile.setLastModified(now));
    }

    @After
    public void tearDown() throws Exception {
        Files.deleteIfExists(oldFile.toPath());
        Files.deleteIfExists(freshFile.toPath());
        Files.deleteIfExists(tmpDir.toPath());
        clearFileTypeResolver();
    }

    @Test
    public void positiveDaysDeletesOnlyOldFiles() {
        Error error = TermuxShellUtils.applyTmpDirRetention(tmpDir.getAbsolutePath(), 3);
        assertNull(error);
        assertFalse("old file should be deleted", oldFile.exists());
        assertTrue("fresh file should remain", freshFile.exists());
    }

    @Test
    public void zeroDaysClearsDirectory() {
        Error error = TermuxShellUtils.applyTmpDirRetention(tmpDir.getAbsolutePath(), 0);
        assertNull(error);
        assertFalse("old file should be deleted", oldFile.exists());
        assertFalse("fresh file should be deleted", freshFile.exists());
        assertTrue("directory should remain", tmpDir.exists());
    }

    @Test
    public void negativeDaysIsNoOp() {
        Error error = TermuxShellUtils.applyTmpDirRetention(tmpDir.getAbsolutePath(), -1);
        assertNull(error);
        assertTrue("old file should remain", oldFile.exists());
        assertTrue("fresh file should remain", freshFile.exists());
    }

    private static void installFileTypeResolver() throws Exception {
        Class<?> resolverType = Class.forName("com.termux.shared.file.FileUtils$FileTypeResolver");
        Object resolver = Proxy.newProxyInstance(resolverType.getClassLoader(),
            new Class<?>[] { resolverType }, (proxy, method, args) -> {
                String path = (String) args[0];
                boolean followLinks = (Boolean) args[1];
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
        Method setter = FileUtils.class.getDeclaredMethod("setFileTypeResolverForTests", resolverType);
        setter.setAccessible(true);
        setter.invoke(null, resolver);
    }

    private static void clearFileTypeResolver() throws Exception {
        Class<?> resolverType = Class.forName("com.termux.shared.file.FileUtils$FileTypeResolver");
        Method setter = FileUtils.class.getDeclaredMethod("setFileTypeResolverForTests", resolverType);
        setter.setAccessible(true);
        setter.invoke(null, new Object[] { null });
    }
}

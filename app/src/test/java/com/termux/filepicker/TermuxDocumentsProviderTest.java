package com.termux.filepicker;

import android.database.Cursor;
import android.provider.DocumentsContract.Document;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.ConscryptMode;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.junit.Assume.assumeTrue;

/**
 * The provider is mostly a thin shell over {@link File}, but its document-id checks and its search
 * walk are its own: a walk that trusts a plain string prefix, or that does not tolerate an
 * unlistable directory, is a defect the framework will surface as a crash or as a wrong answer.
 */
@RunWith(RobolectricTestRunner.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class TermuxDocumentsProviderTest {

    private final TermuxDocumentsProvider provider = new TermuxDocumentsProvider();
    private File root;
    private File outsideRoot;

    @Before
    public void setUp() throws IOException {
        root = Files.createTempDirectory("documents-provider-test").toFile().getCanonicalFile();
        outsideRoot = Files.createTempDirectory("documents-provider-outside").toFile().getCanonicalFile();
        provider.setRootForTest(root);
    }

    @After
    public void tearDown() throws IOException {
        provider.setRootForTest(null);
        deleteRecursively(root);
        deleteRecursively(outsideRoot);
    }

    @Test
    public void testChildDocumentsListsDirectChildren() throws Exception {
        file("plain.txt");
        dir("sub");

        List<String> names = names(provider.queryChildDocuments(root.getAbsolutePath(), null, (String) null));

        assertTrue(names.toString(), names.contains("plain.txt"));
        assertTrue(names.toString(), names.contains("sub"));
    }

    @Test
    public void testChildDocumentsOfAFileIsEmptyInsteadOfCrashing() throws Exception {
        File file = file("plain.txt");

        Cursor cursor = provider.queryChildDocuments(file.getAbsolutePath(), null, (String) null);

        assertEquals("a file has no children", 0, cursor.getCount());
    }

    @Test
    public void testChildDocumentsOfAnUnlistableDirectoryIsEmptyInsteadOfCrashing() throws Exception {
        File locked = dir("locked");
        file(locked, "hidden.txt");
        assumeTrue("filesystem ignores directory permissions", lock(locked));

        try {
            Cursor cursor = provider.queryChildDocuments(locked.getAbsolutePath(), null, (String) null);

            assertEquals(0, cursor.getCount());
        } finally {
            unlock(locked);
        }
    }

    @Test
    public void testChildDocumentsSkipsDanglingSymlink() throws Exception {
        file("plain.txt");
        symlink("dangling.txt", new File(root, "missing.txt"));

        List<String> names = names(provider.queryChildDocuments(root.getAbsolutePath(), null, (String) null));

        assertTrue(names.toString(), names.contains("plain.txt"));
        assertFalse("dangling symlink must not break or appear in listing",
            names.contains("dangling.txt"));
    }

    @Test
    public void testChildDocumentsDoesNotDuplicateSymlinkToInsideFile() throws Exception {
        File target = file("target.txt");
        symlink("link.txt", target);

        List<String> names = names(provider.queryChildDocuments(root.getAbsolutePath(), null, (String) null));

        assertEquals("symlink entries are skipped consistently", "[target.txt]", names.toString());
    }

    @Test
    public void testSearchSkipsDanglingSymlink() throws Exception {
        file("other.txt");
        symlink("dangling-notes.txt", new File(root, "missing.txt"));

        List<String> names = names(provider.querySearchDocuments(root.getAbsolutePath(), "dangling", null));

        assertTrue("dangling symlink must not break search: " + names, names.isEmpty());
    }

    @Test
    public void testSearchDoesNotDuplicateSymlinkToInsideFile() throws Exception {
        File target = file("findme.txt");
        symlink("findme-link.txt", target);

        List<String> names = names(provider.querySearchDocuments(root.getAbsolutePath(), "findme", null));

        assertEquals("symlink entries are skipped consistently", "[findme.txt]", names.toString());
    }

    @Test
    public void testIsChildDocumentAcceptsDescendants() {
        String parent = root.getAbsolutePath();
        String child = new File(root, "notes.txt").getAbsolutePath();
        String grandChild = new File(new File(root, "sub"), "notes.txt").getAbsolutePath();

        assertTrue(provider.isChildDocument(parent, child));
        assertTrue(provider.isChildDocument(parent, grandChild));
    }

    @Test
    public void testIsChildDocumentAcceptsTheParentItself() {
        assertTrue(provider.isChildDocument(root.getAbsolutePath(), root.getAbsolutePath()));
    }

    @Test
    public void testIsChildDocumentRejectsASiblingSharingThePrefix() {
        String parent = root.getAbsolutePath();
        String sibling = new File(parent + "-sibling", "notes.txt").getAbsolutePath();

        assertFalse("a path that only shares the parent's prefix is not inside it",
            provider.isChildDocument(parent, sibling));
    }

    @Test
    public void testSearchMatchesRegardlessOfQueryCase() throws Exception {
        file("Notes.TXT");
        file("other.txt");

        List<String> names = names(provider.querySearchDocuments(root.getAbsolutePath(), "NOTES", null));

        assertEquals("[Notes.TXT]", names.toString());
    }

    @Test
    public void testSearchWalksSubdirectories() throws Exception {
        File sub = dir("sub");
        file(sub, "nested.txt");

        List<String> names = names(provider.querySearchDocuments(root.getAbsolutePath(), "nested", null));

        assertEquals("[nested.txt]", names.toString());
    }

    @Test
    public void testSearchSkipsAnUnlistableDirectory() throws Exception {
        File locked = dir("locked");
        file(locked, "hidden.txt");
        assumeTrue("filesystem ignores directory permissions", lock(locked));

        try {
            Cursor cursor = provider.querySearchDocuments(root.getAbsolutePath(), "hidden", null);

            assertEquals(0, cursor.getCount());
        } finally {
            unlock(locked);
        }
    }

    @Test
    public void testDocumentTypeOfADirectory() throws Exception {
        assertEquals(Document.MIME_TYPE_DIR, provider.getDocumentType(dir("sub").getAbsolutePath()));
    }

    @Test
    public void testDocumentTypeOfAnUnknownExtensionIsOctetStream() throws Exception {
        assertEquals("application/octet-stream",
            provider.getDocumentType(file("archive.unknownextension").getAbsolutePath()));
    }

    @Test
    public void testCreateDocumentAvoidsOverwritingAnExistingFile() throws Exception {
        String first = provider.createDocument(root.getAbsolutePath(), "text/plain", "notes.txt");
        String second = provider.createDocument(root.getAbsolutePath(), "text/plain", "notes.txt");

        assertTrue(new File(first).isFile());
        assertTrue(new File(second).isFile());
        assertFalse("the second create must pick another name", first.equals(second));
        assertTrue(new File(second).getName(), new File(second).getName().startsWith("notes.txt ("));
    }

    @Test
    public void testCreateDocumentWithTheDirectoryMimeTypeMakesADirectory() throws Exception {
        String path = provider.createDocument(root.getAbsolutePath(), Document.MIME_TYPE_DIR, "sub");

        assertTrue(new File(path).isDirectory());
    }

    @Test
    public void testSearchDoesNotLeaveTheRootThroughASiblingPrefix() throws Exception {
        File sibling = new File(root.getParentFile(), root.getName() + "2");
        assertTrue(sibling.mkdirs());
        file(sibling, "secret.txt");
        File link = new File(root, "escape");
        try {
            java.nio.file.Files.createSymbolicLink(link.toPath(), sibling.toPath());
        } catch (IOException | UnsupportedOperationException e) {
            assumeTrue("filesystem cannot create symlinks: " + e, false);
            return;
        }

        try {
            List<String> names = names(provider.querySearchDocuments(root.getAbsolutePath(), "secret", null));

            assertFalse(names.toString(), names.contains("secret.txt"));
        } finally {
            link.delete();
            deleteRecursively(sibling);
        }
    }

    @Test(expected = java.io.FileNotFoundException.class)
    public void testCreateDocumentRejectsATraversingName() throws Exception {
        provider.createDocument(root.getAbsolutePath(), "text/plain", "../escape.txt");
    }

    @Test
    public void testCreateDocumentRejectsASubdirectoryName() throws Exception {
        dir("sub");

        try {
            provider.createDocument(root.getAbsolutePath(), "text/plain", "sub/child.txt");
            fail("expected FileNotFoundException");
        } catch (java.io.FileNotFoundException expected) {
            assertFalse("a rejected name must not create a file",
                new File(new File(root, "sub"), "child.txt").exists());
        }
    }

    @Test
    public void rejectsEscapingDocumentIds() throws Exception {
        File secret = file(outsideRoot, "secret.txt");
        File link = new File(root, "escape-link");
        try {
            Files.createSymbolicLink(link.toPath(), outsideRoot.toPath());
        } catch (IOException | UnsupportedOperationException e) {
            assumeTrue("filesystem cannot create symlinks: " + e, false);
            return;
        }

        try {
            String dotDotId = new File(root, "../" + outsideRoot.getName() + "/secret.txt").getAbsolutePath();
            String absoluteOutsideId = secret.getAbsolutePath();
            String symlinkId = new File(link, "secret.txt").getAbsolutePath();

            for (String escapingId : new String[]{dotDotId, absoluteOutsideId, symlinkId}) {
                assertEscapingDocumentIdRejected(escapingId);
            }
            assertTrue("an escaping id must not delete the target", secret.exists());
        } finally {
            link.delete();
        }
    }

    @Test
    public void rejectsEscapingCreateParent() throws Exception {
        assertFileNotFound("createDocument outside",
            () -> provider.createDocument(outsideRoot.getAbsolutePath(), "text/plain", "escaped.txt"));
        assertFileNotFound("createDocument via dotdot",
            () -> provider.createDocument(new File(root, "../" + outsideRoot.getName()).getAbsolutePath(),
                "text/plain", "escaped.txt"));
        assertFalse(new File(outsideRoot, "escaped.txt").exists());

        String created = provider.createDocument(root.getAbsolutePath(), "text/plain", "valid.txt");
        File createdFile = new File(created);
        assertTrue(createdFile.isFile());
        assertTrue("created file must stay inside root",
            createdFile.getCanonicalPath().startsWith(root.getPath() + File.separator));
    }

    @Test
    public void isChildDocumentRejectsDotDotAndSiblingPrefix() {
        String parent = root.getAbsolutePath();
        String validChild = new File(root, "notes.txt").getAbsolutePath();
        String validGrandChild = new File(new File(root, "sub"), "notes.txt").getAbsolutePath();

        assertTrue(provider.isChildDocument(parent, validChild));
        assertTrue(provider.isChildDocument(parent, validGrandChild));
        assertTrue(provider.isChildDocument(new File(root, "sub").getAbsolutePath(), validGrandChild));

        assertFalse(provider.isChildDocument(parent,
            new File(root, "sub/../notes.txt").getAbsolutePath()));
        assertFalse(provider.isChildDocument(new File(root, "sub/..").getAbsolutePath(), validChild));
        assertFalse(provider.isChildDocument(parent,
            new File(root, "../" + outsideRoot.getName() + "/secret.txt").getAbsolutePath()));

        assertFalse(provider.isChildDocument(parent,
            new File(root.getParentFile(), root.getName() + "-sibling/notes.txt").getAbsolutePath()));
        assertFalse(provider.isChildDocument(parent,
            new File(root, "./notes.txt").getAbsolutePath()));
        assertFalse(provider.isChildDocument(new File(root, "./sub").getAbsolutePath(), validGrandChild));
    }

    private void assertEscapingDocumentIdRejected(String docId) throws Exception {
        assertFileNotFound("queryDocument", () -> provider.queryDocument(docId, null));
        assertFileNotFound("openDocument", () -> provider.openDocument(docId, "r", null));
        assertFileNotFound("queryChildDocuments",
            () -> provider.queryChildDocuments(docId, null, (String) null));
        assertFileNotFound("getDocumentType", () -> provider.getDocumentType(docId));
        assertFileNotFound("deleteDocument", () -> provider.deleteDocument(docId));
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static void assertFileNotFound(String operation, ThrowingRunnable action) throws Exception {
        try {
            action.run();
            fail(operation + " accepted a document id outside the provider root");
        } catch (FileNotFoundException expected) {
            // expected
        }
    }

    private File file(String name) throws IOException {
        return file(root, name);
    }

    private File file(File parent, String name) throws IOException {
        File file = new File(parent, name);
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(new byte[]{'x'});
        }
        return file;
    }

    private File symlink(String linkName, File target) throws IOException {
        File link = new File(root, linkName);
        try {
            Files.createSymbolicLink(link.toPath(), target.toPath());
        } catch (IOException | UnsupportedOperationException e) {
            assumeTrue("filesystem cannot create symlinks: " + e, false);
        }
        return link;
    }

    private File dir(String name) {
        File dir = new File(root, name);
        assertTrue("could not create " + dir, dir.mkdir());
        return dir;
    }

    private static List<String> names(Cursor cursor) {
        List<String> names = new ArrayList<>();
        try {
            int column = cursor.getColumnIndexOrThrow(Document.COLUMN_DISPLAY_NAME);
            while (cursor.moveToNext()) names.add(cursor.getString(column));
        } finally {
            cursor.close();
        }
        return names;
    }

    /** @return whether the directory really became unlistable (a privileged test run may ignore it). */
    private static boolean lock(File dir) {
        dir.setReadable(false, false);
        dir.setExecutable(false, false);
        return dir.listFiles() == null;
    }

    private static void unlock(File dir) {
        dir.setReadable(true, false);
        dir.setExecutable(true, false);
    }

    private static void deleteRecursively(File file) throws IOException {
        if (file == null) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteRecursively(child);
        }
        if (!file.delete() && (file.exists() || Files.isSymbolicLink(file.toPath()))) {
            throw new IOException("could not delete " + file);
        }
    }

}

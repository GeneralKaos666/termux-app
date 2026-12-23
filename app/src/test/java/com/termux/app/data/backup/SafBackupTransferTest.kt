package com.termux.app.data.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class SafBackupTransferTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var root: File
    private val sizes = mutableMapOf<String, Long?>()

    private fun transfer(
        cancellation: () -> Boolean = { false },
        onProgress: (CopyProgress) -> Unit = {},
        freeSpace: (File) -> Long = { Long.MAX_VALUE },
    ) = SafBackupTransfer(onProgress, cancellation, freeSpace)

    @Before
    fun setUp() {
        root = temp.newFolder("backups")
    }

    @Test
    fun `export copies manifest packages and archives and verifies checksum`() {
        val tree = FakeTree(sizes = sizes)
        val dir = backupDir("termux_backup_20260101_000000", "abc")

        val result = transfer().export(dir, tree)

        assertEquals(TransferResult.Success("termux_backup_20260101_000000"), result)
        assertEquals(
            setOf("manifest.json", "packages.txt", "home.tar.gz"),
            tree.namesIn("termux_backup_20260101_000000"),
        )
        assertFalse(tree.namesIn("termux_backup_20260101_000000").contains("SHA256SUMS"))
    }

    @Test
    fun `export checksum mismatch deletes the created directory`() {
        val tree = FakeTree(sizes = sizes)
        val dir = backupDir("termux_backup_x", "abc", checksum = "0".repeat(64))

        val result = transfer().export(dir, tree)

        assertTrue(result is TransferResult.Failed)
        assertTrue(tree.children(null).none { it.name == "termux_backup_x" })
    }

    @Test
    fun `export refuses existing destination and missing archive or manifest`() {
        val existing = transfer().export(
            backupDir("termux_backup_x", "abc"),
            FakeTree(existing = setOf("termux_backup_x"), sizes = sizes),
        )
        assertTrue(existing is TransferResult.Failed)

        val noManifest = temp.newFolder("termux_backup_no_manifest")
        assertTrue(transfer().export(noManifest, FakeTree(sizes = sizes)) is TransferResult.Failed)

        val dir = backupDir("termux_backup_missing", "abc")
        File(dir, "home.tar.gz").delete()
        assertTrue(transfer().export(dir, FakeTree(sizes = sizes)) is TransferResult.Failed)
    }

    @Test
    fun `export progress is indeterminate when provider size is unknown`() {
        val seen = mutableListOf<CopyProgress>()
        sizes["home.tar.gz"] = null
        transfer(onProgress = { seen += it }).export(backupDir("termux_backup_x", "abc"), FakeTree(sizes = sizes))
        assertTrue(seen.any { it.indeterminate })
    }

    @Test
    fun `export cancellation deletes partial output`() {
        val tree = FakeTree(sizes = sizes)
        val result = transfer(cancellation = { true }).export(backupDir("termux_backup_x", "abc"), tree)
        assertEquals(TransferResult.Cancelled, result)
        assertTrue(tree.children(null).isEmpty())
    }

    @Test
    fun `import verifies checksum and copies into destination`() {
        val tree = sourceTree("termux_backup_x", "abc", "abc")

        val result = transfer().importInto(tree, root, emptySet())

        assertEquals(TransferResult.Success("termux_backup_x"), result)
        assertEquals("abc", File(root, "termux_backup_x/home.tar.gz").readText())
        assertTrue(File(root, "termux_backup_x/manifest.json").isFile)
        assertTrue(File(root, "termux_backup_x/packages.txt").isFile)
    }

    @Test
    fun `import collision suffix rewrites staged manifest name`() {
        File(root, "termux_backup_x").mkdirs()
        val tree = sourceTree("termux_backup_x", "abc", "abc")

        val result = transfer().importInto(tree, root, setOf("termux_backup_x"))

        assertEquals(TransferResult.Success("termux_backup_x-2"), result)
        val manifest = File(root, "termux_backup_x-2/manifest.json").readText()
        assertTrue(manifest.contains("\"name\":\"termux_backup_x-2\""))
    }

    @Test
    fun `import checksum mismatch missing files and free space leave no partial directory`() {
        val mismatch = sourceTree("termux_backup_x", "tampered", "abc")
        assertTrue(transfer().importInto(mismatch, root, emptySet()) is TransferResult.Failed)
        assertTrue(root.listFiles().orEmpty().isEmpty())

        val missing = sourceTree("termux_backup_x", "abc", "abc")
        missing.deleteByName("home.tar.gz")
        assertTrue(transfer().importInto(missing, root, emptySet()) is TransferResult.Failed)

        val noRoom = transfer(freeSpace = { 0 }).importInto(sourceTree("termux_backup_x", "abc", "abc"), root, emptySet())
        assertTrue(noRoom is TransferResult.Failed)
        assertTrue(root.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `import creates a fresh local root after probing an existing ancestor`() {
        val freshRoot = File(temp.root, "fresh/termux-backups")
        val checked = mutableListOf<File>()
        val tree = sourceTree("termux_backup_x", "abc", "abc")

        val result = transfer(freeSpace = { path ->
            checked += path
            require(path.exists()) { "probed path must exist: ${path.path}" }
            Long.MAX_VALUE
        }).importInto(tree, freshRoot, emptySet())

        assertEquals(TransferResult.Success("termux_backup_x"), result)
        assertTrue(freshRoot.isDirectory)
        assertEquals(temp.root, checked.single())
    }

    @Test
    fun `import cancels without leaving a partial directory`() {
        val tree = sourceTree("termux_backup_x", "abc", "abc")

        val result = transfer(cancellation = { true }).importInto(tree, root, emptySet())

        assertEquals(TransferResult.Cancelled, result)
        assertTrue(root.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `import synthesizes an unsafe manifest name and rewrites the staged manifest`() {
        val tree = sourceTree("../evil", "abc", "abc")

        val result = transfer().importInto(tree, root, emptySet())

        assertEquals(TransferResult.Success("termux_backup_20260101_101530"), result)
        val manifest = File(root, "termux_backup_20260101_101530/manifest.json").readText()
        assertTrue(manifest.contains("\"name\":\"termux_backup_20260101_101530\""))
    }

    @Test
    fun `import rejects missing manifest and old SHA256SUMS directories`() {
        val old = FakeTree(sizes = sizes, name = "termux_backup_old")
        old.writeRootFile("home.tar.gz", "abc".toByteArray())
        old.writeRootFile("SHA256SUMS", "${sha("abc")}  home.tar.gz".toByteArray())

        val result = transfer().importInto(old, root, emptySet())

        assertTrue(result is TransferResult.Failed)
        assertTrue(root.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `import rejects unsafe provider file names`() {
        val tree = sourceTree("termux_backup_x", "abc", "abc")
        tree.writeRootFile("../evil", "boom".toByteArray())

        val result = transfer().importInto(tree, root, emptySet())

        assertTrue(result is TransferResult.Failed)
        assertFalse(File(root.parentFile, "evil").exists())
    }

    private fun backupDir(name: String, payload: String, checksum: String = sha(payload)): File {
        val dir = temp.newFolder(name)
        File(dir, "manifest.json").writeText(manifest(name, payload, checksum))
        File(dir, "packages.txt").writeText("bash\n")
        File(dir, "home.tar.gz").writeText(payload)
        return dir
    }

    private fun manifest(name: String, payload: String, checksum: String) =
        """{"name":"$name","date":"2026-01-01T10:15:30Z","label":"pre","version":"1.4.0","compression":"gz",""" +
            """"files":{"home":{"archive":"home.tar.gz","size":${payload.length},"checksum":"$checksum"}},""" +
            """"packages":["bash"]}"""

    private fun sourceTree(name: String, payload: String, checksumFor: String): FakeTree {
        val tree = FakeTree(sizes = sizes, name = "Backups")
        tree.writeRootFile("manifest.json", manifest(name, payload, sha(checksumFor)).toByteArray())
        tree.writeRootFile("packages.txt", "bash\n".toByteArray())
        tree.writeRootFile("home.tar.gz", payload.toByteArray())
        return tree
    }

    private fun sha(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

    private class FakeTree(
        private val existing: Set<String> = emptySet(),
        private val sizes: Map<String, Long?> = emptyMap(),
        private val name: String = "Backups",
    ) : SafDocumentTree {

        private class Node(val id: String, val name: String, val size: Long?, val parent: String?) {
            val bytes = ByteArrayOutputStream()
            var isDir = false
        }

        private val nodes = linkedMapOf<String, Node>()
        private var counter = 0

        init {
            existing.forEach { name ->
                nodes["dir-$name"] = Node("dir-$name", name, null, null).also { it.isDir = true }
            }
        }

        override fun displayName(): String = name

        override fun children(parent: SafDocumentTree.Document?): List<SafDocumentTree.Document> =
            nodes.values.filter { it.parent == parent?.id }.map { SafDocumentTree.Document(it.id, it.name, it.size) }

        override fun createDirectory(name: String): SafDocumentTree.Document {
            val node = Node("dir-$name", name, null, null).also { it.isDir = true }
            nodes[node.id] = node
            return SafDocumentTree.Document(node.id, node.name, node.size)
        }

        override fun createFile(parent: SafDocumentTree.Document, name: String): SafDocumentTree.Document {
            val node = Node("file-${counter++}-$name", name, sizes[name], parent.id)
            nodes[node.id] = node
            return SafDocumentTree.Document(node.id, node.name, node.size)
        }

        override fun openInput(document: SafDocumentTree.Document): InputStream =
            ByteArrayInputStream(nodes.getValue(document.id).bytes.toByteArray())

        override fun openOutput(document: SafDocumentTree.Document): OutputStream =
            nodes.getValue(document.id).bytes

        override fun delete(document: SafDocumentTree.Document): Boolean {
            nodes.remove(document.id)
            return true
        }

        fun writeRootFile(name: String, bytes: ByteArray) {
            val node = Node("file-${counter++}-$name", name, bytes.size.toLong(), null)
            node.bytes.write(bytes)
            nodes[node.id] = node
        }

        fun deleteByName(name: String) {
            nodes.values.removeAll { it.name == name && !it.isDir }
        }

        fun namesIn(dirName: String): Set<String> {
            val dir = nodes.values.firstOrNull { it.name == dirName && it.isDir } ?: return emptySet()
            return nodes.values.filter { it.parent == dir.id }.map { it.name }.toSet()
        }
    }
}

package com.termux.app.data.backup

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [28])
class BackupScriptProvisionerTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var root: File
    private lateinit var install: File
    private lateinit var link: File

    @Before
    fun setUp() {
        root = tmp.newFolder("root")
        install = File(root, "lib/termux-sync")
        link = File(root, "bin/termux-sync")
    }

    private fun source(version: String = "1.4.0") = object : BackupAssetSource {
        override fun files() = listOf("VERSION", "termux-sync.py", "termux-sync", "LICENSE")
        override fun read(path: String) = when (path) {
            "VERSION" -> version.toByteArray()
            "termux-sync.py" -> "#!/usr/bin/env python3\n".toByteArray()
            "termux-sync" -> "#!/data/data/com.termux/files/usr/bin/bash\nexec python3\n".toByteArray()
            "LICENSE" -> "MIT".toByteArray()
            else -> error("unexpected $path")
        }
    }

    @Test
    fun `concurrent provisions do not delete each other's staging`() {
        val slow = object : BackupAssetSource {
            override fun files() = source().files()
            override fun read(path: String): ByteArray {
                Thread.sleep(20)
                return source().read(path)
            }
        }
        val first = BackupScriptProvisioner(slow, install, link)
        val second = BackupScriptProvisioner(slow, install, link)
        val results = java.util.Collections.synchronizedList(mutableListOf<ProvisionResult>())
        val threads = listOf(first, second).map { provisioner ->
            Thread { results += provisioner.provision(force = true) }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join(30_000) }

        assertEquals(2, results.size)
        assertTrue(results.all { it is ProvisionResult.Installed })
        assertEquals("1.4.0", File(install, ".app-version").readText())
        assertTrue(File(install, "termux-sync").canExecute())
    }

    @Test
    fun `fresh install copies flat files and links dispatcher`() {
        val p = BackupScriptProvisioner(source(), install, link)

        assertEquals(ProvisionResult.Installed("1.4.0"), p.provision())
        assertTrue(File(install, "termux-sync").canExecute())
        assertTrue(File(install, "termux-sync.py").isFile)
        assertTrue(File(install, "LICENSE").isFile)
        assertEquals(
            File(install, "termux-sync").absolutePath,
            Files.readSymbolicLink(link.toPath()).toString(),
        )
        assertEquals("1.4.0", File(install, ".app-version").readText())
    }

    @Test
    fun `dispatcher is owner-only executable`() {
        BackupScriptProvisioner(source(), install, link).provision()
        assertEquals(
            setOf(
                java.nio.file.attribute.PosixFilePermission.OWNER_READ,
                java.nio.file.attribute.PosixFilePermission.OWNER_WRITE,
                java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE,
            ),
            Files.getPosixFilePermissions(File(install, "termux-sync").toPath()),
        )
    }

    @Test
    fun `matching version is a no-op and repairs missing link`() {
        val p = BackupScriptProvisioner(source(), install, link)
        p.provision()
        File(install, "termux-sync.py").writeText("local edit")
        link.delete()

        assertEquals(ProvisionResult.UpToDate, p.provision())
        assertEquals("local edit", File(install, "termux-sync.py").readText())
        assertTrue(Files.isSymbolicLink(link.toPath()))
    }

    @Test
    fun `mismatched version overwrites and force overwrites`() {
        val first = BackupScriptProvisioner(source("1.3.11"), install, link)
        first.provision()
        val next = BackupScriptProvisioner(source("1.4.0"), install, link)
        assertEquals(ProvisionResult.Installed("1.4.0"), next.provision())
        assertEquals("1.4.0", File(install, ".app-version").readText())

        File(install, "termux-sync.py").writeText("local edit")
        assertEquals(ProvisionResult.Installed("1.4.0"), next.provision(force = true))
        assertEquals("#!/usr/bin/env python3\n", File(install, "termux-sync.py").readText())
    }

    @Test
    fun `install fails cleanly when python entry is missing`() {
        val onlyDispatcherAndVersion = object : BackupAssetSource {
            override fun files() = listOf("VERSION", "termux-sync", "LICENSE")
            override fun read(path: String) = when (path) {
                "VERSION" -> "1.4.0".toByteArray()
                "termux-sync" -> "#!/bin/bash\n".toByteArray()
                "LICENSE" -> "MIT".toByteArray()
                else -> error("unexpected $path")
            }
        }
        val result = BackupScriptProvisioner(onlyDispatcherAndVersion, install, link).provision()
        assertEquals(ProvisionResult.Installed("1.4.0"), result)
        // Missing py file is reported not current, so the next provision rewrites rather than trusting it.
        assertFalse(BackupScriptProvisioner(onlyDispatcherAndVersion, install, link).isCurrent())
    }

    @Test
    fun `legacy app-managed install and link are removed on provision`() {
        val legacyDir = File(root, "lib/termux-backup").apply { mkdirs() }
        File(legacyDir, ".app-version").writeText("1.1.0")
        File(legacyDir, "termux-backup").writeText("old")
        File(root, "bin").mkdirs()
        val legacyLink = File(root, "bin/termux-backup")
        Files.createSymbolicLink(legacyLink.toPath(), File(legacyDir, "termux-backup").toPath())

        assertEquals(ProvisionResult.Installed("1.4.0"), BackupScriptProvisioner(source(), install, link).provision())
        assertFalse(legacyDir.exists())
        assertFalse(legacyLink.exists())
    }

    @Test
    fun `unmarked legacy folder and regular bin file are preserved`() {
        val legacyDir = File(root, "lib/termux-backup").apply { mkdirs() }
        File(legacyDir, "user-file").writeText("keep")
        File(root, "bin").mkdirs()
        val legacyBin = File(root, "bin/termux-backup")
        legacyBin.writeText("user script")

        BackupScriptProvisioner(source(), install, link).provision()

        assertTrue(legacyDir.exists())
        assertEquals("keep", File(legacyDir, "user-file").readText())
        assertEquals("user script", legacyBin.readText())
    }
}

package com.termux.app.data.backup

import android.content.Context
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.UUID

/** Read access to the `termux-sync` assets packaged in the APK. */
interface BackupAssetSource {
    /** Relative asset paths under the `termux-sync/` asset root, including `VERSION`. */
    fun files(): List<String>

    /** Reads the asset at [path], relative to the `termux-sync/` asset root. */
    fun read(path: String): ByteArray
}

/** [BackupAssetSource] backed by the APK assets rooted at `termux-sync/`. */
class ApkAssetSource(private val context: Context) : BackupAssetSource {

    override fun files(): List<String> =
        (context.assets.list(ASSET_ROOT) ?: emptyArray()).toList()

    override fun read(path: String): ByteArray =
        context.assets.open("$ASSET_ROOT/$path").use { it.readBytes() }

    private companion object {
        const val ASSET_ROOT = "termux-sync"
    }
}

/** Outcome of [BackupScriptProvisioner.provision]. */
sealed interface ProvisionResult {
    /** The installed version already matches the bundled one. */
    data object UpToDate : ProvisionResult

    /** The bundle was (re)installed at the given version. */
    data class Installed(val version: String) : ProvisionResult

    /** The install failed; the message names the path involved. */
    data class Failed(val message: String) : ProvisionResult
}

/**
 * Installs the `termux-sync` tree from APK assets into the Termux prefix.
 *
 * The whole tree is staged in a temp directory — inside [installDir] when it already exists, so
 * an unwritable install dir fails the install, otherwise next to it — and `.app-version` is
 * written last inside the staged tree. The staged directory is then swapped into place by rename,
 * so a half-written copy can never replace a good install. The `bin` symlink is refreshed only as
 * an explicit effect of [provision], never from [isCurrent] or [bundledVersion].
 */
class BackupScriptProvisioner(
    private val assets: BackupAssetSource,
    private val installDir: File,
    private val binLink: File,
) : BackupProvisioner {

    private val versionFile: File get() = File(installDir, VERSION_FILE)

    /** Version string from the bundled assets, or null when it cannot be read. */
    fun bundledVersion(): String? = try {
        String(assets.read(VERSION_ASSET)).trim().ifEmpty { null }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    /** True when the installed version matches and the dispatcher and Python source are present. */
    fun isCurrent(): Boolean {
        val bundled = bundledVersion() ?: return false
        val dispatcher = File(installDir, DISPATCHER_ASSET)
        return try {
            versionFile.exists() &&
                versionFile.readText().trim() == bundled &&
                dispatcher.exists() &&
                dispatcher.canExecute() &&
                File(installDir, PYTHON_ASSET).isFile
        } catch (_: IOException) {
            false
        }
    }

    /**
     * Installs or refreshes the tool tree, or reports [ProvisionResult.UpToDate] when [force] is
     * false and the installed version matches. Never throws: any failure is reported as
     * [ProvisionResult.Failed].
     */
    override fun provision(force: Boolean): ProvisionResult = synchronized(INSTALL_LOCK) {
        provisionLocked(force)
    }

    private fun provisionLocked(force: Boolean): ProvisionResult {
        if (!force && isCurrent()) {
            // The install itself is fine, but the bin link may have gone missing or stale
            // (e.g. a deleted or repurposed $PREFIX/bin); re-assert it without rewriting the
            // install so the command self-heals on the next provision.
            return try {
                binLink.absoluteFile.parentFile?.mkdirs()
                refreshLink(File(installDir, DISPATCHER_ASSET).absolutePath)
                cleanupLegacy()
                ProvisionResult.UpToDate
            } catch (e: IOException) {
                ProvisionResult.Failed("$binLink: ${e.message}")
            } catch (e: SecurityException) {
                ProvisionResult.Failed("$binLink: ${e.message}")
            }
        }
        val version = bundledVersion()
            ?: return ProvisionResult.Failed("$installDir: cannot read bundled VERSION asset")
        return try {
            installInto(version).also { if (it is ProvisionResult.Installed) cleanupLegacy() }
        } catch (e: IOException) {
            ProvisionResult.Failed("$installDir: ${e.message}")
        } catch (e: SecurityException) {
            ProvisionResult.Failed("$installDir: ${e.message}")
        }
    }

    private fun installInto(version: String): ProvisionResult {
        val parent = installDir.absoluteFile.parentFile
            ?: return ProvisionResult.Failed("$installDir: no parent directory")
        // Stage inside the existing dir: creating the staging dir there proves the
        // install dir itself is writable before anything is swapped.
        val stagedInside = installDir.exists()
        val stagingRoot = if (stagedInside) installDir else parent
        if (stagedInside && !installDir.isDirectory) {
            return ProvisionResult.Failed("$installDir: not a directory")
        }
        if (!stagedInside && !parent.isDirectory && !parent.mkdirs()) {
            return ProvisionResult.Failed("$parent: cannot create directory")
        }
        var staging = File(stagingRoot, STAGING_PREFIX + suffix())
        if (!staging.mkdir()) {
            return ProvisionResult.Failed("$stagingRoot: cannot create staging directory")
        }
        val previous = File(parent, OLD_PREFIX + suffix())
        try {
            for (path in assets.files()) {
                val target = File(staging, path)
                target.parentFile?.mkdirs()
                target.writeBytes(assets.read(path))
                if (path == DISPATCHER_ASSET) makeExecutable(target)
            }
            // Written last so its presence marks a complete staged tree.
            File(staging, VERSION_FILE).writeText(version)

            // Swap: move the old install aside, put the staged tree in its place.
            previous.deleteRecursively()
            if (stagedInside && !installDir.renameTo(previous)) {
                return ProvisionResult.Failed("$installDir: cannot move old install aside")
            }
            val staged = if (stagedInside) File(previous, staging.name) else staging
            if (!staged.renameTo(installDir)) {
                // Put the old install back so a broken tree never takes its place.
                if (stagedInside) previous.renameTo(installDir)
                return ProvisionResult.Failed("$installDir: cannot move staged install into place")
            }
            previous.deleteRecursively()
            // The staged tree has become [installDir]; point [staging] away so the
            // cleanup below cannot delete the fresh install.
            staging = File(previous, CLEANED_UP)

            binLink.absoluteFile.parentFile?.mkdirs()
            refreshLink(File(installDir, DISPATCHER_ASSET).absolutePath)
            return ProvisionResult.Installed(version)
        } finally {
            staging.deleteRecursively()
            // A failed swap can leave the previous install under .old-*; keep it only when the
            // live install is missing (the restore failed), otherwise it is orphaned garbage.
            if (installDir.exists()) previous.deleteRecursively()
        }
    }

    /** Removes app-managed `termux-backup` files only; user folders/scripts are left untouched. */
    private fun cleanupLegacy() {
        runCatching {
            val legacyDir = File(installDir.absoluteFile.parentFile, LEGACY_NAME)
            val legacyLink = File(binLink.absoluteFile.parentFile, LEGACY_NAME)
            if (Files.isSymbolicLink(legacyLink.toPath())) {
                val expected = File(legacyDir, LEGACY_NAME).toPath().normalize()
                val target = runCatching { Files.readSymbolicLink(legacyLink.toPath()).normalize() }.getOrNull()
                if (target == expected) Files.deleteIfExists(legacyLink.toPath())
            }
            if (File(legacyDir, VERSION_FILE).isFile) legacyDir.deleteRecursively()
        }
    }

    /** Replaces [binLink] with a symlink to [target], removing any stale link first. */
    private fun refreshLink(target: String) {
        Files.deleteIfExists(binLink.toPath())
        Files.createSymbolicLink(binLink.toPath(), File(target).toPath())
    }

    /**
     * Makes [file] mode 700: owner rwx only. The shell runs under this app's own uid, so group and
     * other bits buy nothing and would only widen what the script exposes.
     */
    private fun makeExecutable(file: File) {
        try {
            Files.setPosixFilePermissions(
                file.toPath(),
                java.nio.file.attribute.PosixFilePermissions.fromString("rwx------"),
            )
            return
        } catch (_: UnsupportedOperationException) {
            // Fall through to the portable calls below.
        }
        file.setReadable(true, true)
        file.setExecutable(true, true)
    }

    private fun suffix(): String = UUID.randomUUID().toString()

    private companion object {
        /**
         * Serialises installs across instances: two provisions share the staging/`.old-*` names
         * inside [installDir], so one could otherwise delete the other's tree mid-swap.
         */
        val INSTALL_LOCK = Any()

        const val VERSION_ASSET = "VERSION"
        const val VERSION_FILE = ".app-version"
        const val DISPATCHER_ASSET = "termux-sync"
        const val PYTHON_ASSET = "termux-sync.py"
        const val LEGACY_NAME = "termux-backup"
        const val STAGING_PREFIX = ".tmp-"
        const val OLD_PREFIX = ".old-"
        const val CLEANED_UP = ".deleted"
    }
}

package com.termux.shared.file;

import android.system.ErrnoException;
import android.system.Os;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.termux.shared.errors.Error;
import com.termux.shared.errors.FunctionErrno;
import com.termux.shared.file.filesystem.FileType;
import com.termux.shared.file.filesystem.FileTypes;
import com.termux.shared.logger.Logger;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Copying and moving of files and directory trees.
 *
 * The {@code LOG_TAG} intentionally keeps the value used by {@link FileUtils}, so the output of a
 * copy or move operation is unchanged now that the implementation lives here.
 */
public class FileCopyMove {

    private static final String LOG_TAG = "FileUtils";

    /**
     * Copy a regular file from {@code sourceFilePath} to {@code destFilePath}.
     *
     * This function is a wrapper for
     * {@link #copyOrMoveFile(String, String, String, boolean, boolean, int, boolean, boolean)}.
     *
     * If destination file already exists, then it will be overwritten, but only if its a regular
     * file, otherwise an error will be returned.
     *
     * @param label The optional label for file to copy. This can optionally be {@code null}.
     * @param srcFilePath The {@code source path} for file to copy.
     * @param destFilePath The {@code destination path} for file to copy.
     * @param ignoreNonExistentSrcFile The {@code boolean} that decides if it should be considered an
     *                              error if source file to copied doesn't exist.
     * @return Returns the {@code error} if copy was not successful, otherwise {@code null}.
     */
    public static Error copyRegularFile(final String label, final String srcFilePath, final String destFilePath, final boolean ignoreNonExistentSrcFile) {
        return copyOrMoveFile(label, srcFilePath, destFilePath,
            false, ignoreNonExistentSrcFile, FileType.REGULAR.getValue(),
            true, true);
    }

    /**
     * Move a regular file from {@code sourceFilePath} to {@code destFilePath}.
     *
     * This function is a wrapper for
     * {@link #copyOrMoveFile(String, String, String, boolean, boolean, int, boolean, boolean)}.
     *
     * If destination file already exists, then it will be overwritten, but only if its a regular
     * file, otherwise an error will be returned.
     *
     * @param label The optional label for file to move. This can optionally be {@code null}.
     * @param srcFilePath The {@code source path} for file to move.
     * @param destFilePath The {@code destination path} for file to move.
     * @param ignoreNonExistentSrcFile The {@code boolean} that decides if it should be considered an
     *                              error if source file to moved doesn't exist.
     * @return Returns the {@code error} if move was not successful, otherwise {@code null}.
     */
    public static Error moveRegularFile(final String label, final String srcFilePath, final String destFilePath, final boolean ignoreNonExistentSrcFile) {
        return copyOrMoveFile(label, srcFilePath, destFilePath,
            true, ignoreNonExistentSrcFile, FileType.REGULAR.getValue(),
            true, true);
    }

    /**
     * Copy a directory file from {@code sourceFilePath} to {@code destFilePath}.
     *
     * This function is a wrapper for
     * {@link #copyOrMoveFile(String, String, String, boolean, boolean, int, boolean, boolean)}.
     *
     * If destination file already exists, then it will be overwritten, but only if its a directory
     * file, otherwise an error will be returned.
     *
     * @param label The optional label for file to copy. This can optionally be {@code null}.
     * @param srcFilePath The {@code source path} for file to copy.
     * @param destFilePath The {@code destination path} for file to copy.
     * @param ignoreNonExistentSrcFile The {@code boolean} that decides if it should be considered an
     *                              error if source file to copied doesn't exist.
     * @return Returns the {@code error} if copy was not successful, otherwise {@code null}.
     */
    public static Error copyDirectoryFile(final String label, final String srcFilePath, final String destFilePath, final boolean ignoreNonExistentSrcFile) {
        return copyOrMoveFile(label, srcFilePath, destFilePath,
            false, ignoreNonExistentSrcFile, FileType.DIRECTORY.getValue(),
            true, true);
    }

    /**
     * Move a directory file from {@code sourceFilePath} to {@code destFilePath}.
     *
     * This function is a wrapper for
     * {@link #copyOrMoveFile(String, String, String, boolean, boolean, int, boolean, boolean)}.
     *
     * If destination file already exists, then it will be overwritten, but only if its a directory
     * file, otherwise an error will be returned.
     *
     * @param label The optional label for file to move. This can optionally be {@code null}.
     * @param srcFilePath The {@code source path} for file to move.
     * @param destFilePath The {@code destination path} for file to move.
     * @param ignoreNonExistentSrcFile The {@code boolean} that decides if it should be considered an
     *                              error if source file to moved doesn't exist.
     * @return Returns the {@code error} if move was not successful, otherwise {@code null}.
     */
    public static Error moveDirectoryFile(final String label, final String srcFilePath, final String destFilePath, final boolean ignoreNonExistentSrcFile) {
        return copyOrMoveFile(label, srcFilePath, destFilePath,
            true, ignoreNonExistentSrcFile, FileType.DIRECTORY.getValue(),
            true, true);
    }

    /**
     * Copy a symlink file from {@code sourceFilePath} to {@code destFilePath}.
     *
     * This function is a wrapper for
     * {@link #copyOrMoveFile(String, String, String, boolean, boolean, int, boolean, boolean)}.
     *
     * If destination file already exists, then it will be overwritten, but only if its a symlink
     * file, otherwise an error will be returned.
     *
     * @param label The optional label for file to copy. This can optionally be {@code null}.
     * @param srcFilePath The {@code source path} for file to copy.
     * @param destFilePath The {@code destination path} for file to copy.
     * @param ignoreNonExistentSrcFile The {@code boolean} that decides if it should be considered an
     *                              error if source file to copied doesn't exist.
     * @return Returns the {@code error} if copy was not successful, otherwise {@code null}.
     */
    public static Error copySymlinkFile(final String label, final String srcFilePath, final String destFilePath, final boolean ignoreNonExistentSrcFile) {
        return copyOrMoveFile(label, srcFilePath, destFilePath,
            false, ignoreNonExistentSrcFile, FileType.SYMLINK.getValue(),
            true, true);
    }

    /**
     * Move a symlink file from {@code sourceFilePath} to {@code destFilePath}.
     *
     * This function is a wrapper for
     * {@link #copyOrMoveFile(String, String, String, boolean, boolean, int, boolean, boolean)}.
     *
     * If destination file already exists, then it will be overwritten, but only if its a symlink
     * file, otherwise an error will be returned.
     *
     * @param label The optional label for file to move. This can optionally be {@code null}.
     * @param srcFilePath The {@code source path} for file to move.
     * @param destFilePath The {@code destination path} for file to move.
     * @param ignoreNonExistentSrcFile The {@code boolean} that decides if it should be considered an
     *                              error if source file to moved doesn't exist.
     * @return Returns the {@code error} if move was not successful, otherwise {@code null}.
     */
    public static Error moveSymlinkFile(final String label, final String srcFilePath, final String destFilePath, final boolean ignoreNonExistentSrcFile) {
        return copyOrMoveFile(label, srcFilePath, destFilePath,
            true, ignoreNonExistentSrcFile, FileType.SYMLINK.getValue(),
            true, true);
    }

    /**
     * Copy a file from {@code sourceFilePath} to {@code destFilePath}.
     *
     * This function is a wrapper for
     * {@link #copyOrMoveFile(String, String, String, boolean, boolean, int, boolean, boolean)}.
     *
     * If destination file already exists, then it will be overwritten, but only if its the same file
     * type as the source, otherwise an error will be returned.
     *
     * @param label The optional label for file to copy. This can optionally be {@code null}.
     * @param srcFilePath The {@code source path} for file to copy.
     * @param destFilePath The {@code destination path} for file to copy.
     * @param ignoreNonExistentSrcFile The {@code boolean} that decides if it should be considered an
     *                              error if source file to copied doesn't exist.
     * @return Returns the {@code error} if copy was not successful, otherwise {@code null}.
     */
    public static Error copyFile(final String label, final String srcFilePath, final String destFilePath, final boolean ignoreNonExistentSrcFile) {
        return copyOrMoveFile(label, srcFilePath, destFilePath,
            false, ignoreNonExistentSrcFile, FileTypes.FILE_TYPE_NORMAL_FLAGS,
            true, true);
    }

    /**
     * Move a file from {@code sourceFilePath} to {@code destFilePath}.
     *
     * This function is a wrapper for
     * {@link #copyOrMoveFile(String, String, String, boolean, boolean, int, boolean, boolean)}.
     *
     * If destination file already exists, then it will be overwritten, but only if its the same file
     * type as the source, otherwise an error will be returned.
     *
     * @param label The optional label for file to move. This can optionally be {@code null}.
     * @param srcFilePath The {@code source path} for file to move.
     * @param destFilePath The {@code destination path} for file to move.
     * @param ignoreNonExistentSrcFile The {@code boolean} that decides if it should be considered an
     *                              error if source file to moved doesn't exist.
     * @return Returns the {@code error} if move was not successful, otherwise {@code null}.
     */
    public static Error moveFile(final String label, final String srcFilePath, final String destFilePath, final boolean ignoreNonExistentSrcFile) {
        return copyOrMoveFile(label, srcFilePath, destFilePath,
            true, ignoreNonExistentSrcFile, FileTypes.FILE_TYPE_NORMAL_FLAGS,
            true, true);
    }

    /**
     * Copy or move a file from {@code sourceFilePath} to {@code destFilePath}.
     *
     * The {@code sourceFilePath} and {@code destFilePath} must be the canonical path to the source
     * and destination since symlinks will not be followed.
     *
     * If the {@code sourceFilePath} or {@code destFilePath} is a canonical path to a directory,
     * then any symlink files found under the directory will be deleted, but not their targets when
     * deleting source after move and deleting destination before copy/move.
     *
     * @param label The optional label for file to copy or move. This can optionally be {@code null}.
     * @param srcFilePath The {@code source path} for file to copy or move.
     * @param destFilePath The {@code destination path} for file to copy or move.
     * @param moveFile The {@code boolean} that decides if source file needs to be copied or moved.
     *                 If set to {@code true}, then source file will be moved, otherwise it will be
     *                 copied.
     * @param ignoreNonExistentSrcFile The {@code boolean} that decides if it should be considered an
     *                              error if source file to copied or moved doesn't exist.
     * @param allowedFileTypeFlags The flags that are matched against the source file's {@link FileType}
     *                             to see if it should be copied/moved or not. This is a safety measure
     *                             to prevent accidental copy/move/delete of the wrong type of file,
     *                             like a directory instead of a regular file. You can pass
     *                             {@link FileTypes#FILE_TYPE_ANY_FLAGS} to allow copy/move of any file type.
     * @param overwrite The {@code boolean} that decides if destination file should be overwritten if
     *                  it already exists. If set to {@code true}, then destination file will be
     *                  deleted before source is copied or moved.
     * @param overwriteOnlyIfDestSameFileTypeAsSrc The {@code boolean} that decides if overwrite should
     *                                         only be done if destination file is also the same file
     *                                          type as the source file.
     * @return Returns the {@code error} if copy or move was not successful, otherwise {@code null}.
     */
    public static Error copyOrMoveFile(String label, final String srcFilePath, final String destFilePath,
                                       final boolean moveFile, final boolean ignoreNonExistentSrcFile, int allowedFileTypeFlags,
                                       final boolean overwrite, final boolean overwriteOnlyIfDestSameFileTypeAsSrc) {
        label = (label == null || label.isEmpty() ? "" : label + " ");
        if (srcFilePath == null || srcFilePath.isEmpty()) return FunctionErrno.ERRNO_NULL_OR_EMPTY_PARAMETER.getError(label + "source file path", "copyOrMoveFile");
        if (destFilePath == null || destFilePath.isEmpty()) return FunctionErrno.ERRNO_NULL_OR_EMPTY_PARAMETER.getError(label + "destination file path", "copyOrMoveFile");

        String mode = (moveFile ? "Moving" : "Copying");
        String modePast = (moveFile ? "moved" : "copied");

        Error error;

        try {
            Logger.logVerbose(LOG_TAG, mode + " " + label + "source file from \"" + srcFilePath + "\" to destination \"" + destFilePath + "\"");

            File srcFile = new File(srcFilePath);
            File destFile = new File(destFilePath);

            FileType srcFileType = FileUtils.getFileType(srcFilePath, false);
            FileType destFileType = FileUtils.getFileType(destFilePath, false);

            String srcFileCanonicalPath = srcFile.getCanonicalPath();
            String destFileCanonicalPath = destFile.getCanonicalPath();

            // If source file does not exist
            if (srcFileType == FileType.NO_EXIST) {
                // If copy or move is to be ignored if source file is not found
                if (ignoreNonExistentSrcFile)
                    return null;
                    // Else return with error
                else {
                    label += "source file";
                    return FileUtilsErrno.ERRNO_FILE_NOT_FOUND_AT_PATH.getError(label, srcFilePath).setLabel(label);
                }
            }

            // If the file type of the source file does not exist in the allowedFileTypeFlags, then return with error
            if ((allowedFileTypeFlags & srcFileType.getValue()) <= 0)
                return FileUtilsErrno.ERRNO_FILE_NOT_AN_ALLOWED_FILE_TYPE.getError(label + "source file meant to be " + modePast, srcFilePath, FileTypes.convertFileTypeFlagsToNamesString(allowedFileTypeFlags));

            // If source and destination file path are the same
            if (srcFileCanonicalPath.equals(destFileCanonicalPath))
                return FileUtilsErrno.ERRNO_COPYING_OR_MOVING_FILE_TO_SAME_PATH.getError(mode + " " + label + "source file", srcFilePath, destFilePath);

            // If destination exists
            boolean destExists = destFileType != FileType.NO_EXIST;
            if (destExists) {
                // If destination must not be overwritten
                if (!overwrite) {
                    return null;
                }

                // If overwriteOnlyIfDestSameFileTypeAsSrc is enabled but destination file does not match source file type
                if (overwriteOnlyIfDestSameFileTypeAsSrc && destFileType != srcFileType)
                    return FileUtilsErrno.ERRNO_CANNOT_OVERWRITE_A_DIFFERENT_FILE_TYPE.getError(label + "source file", mode.toLowerCase(Locale.ROOT), srcFilePath, destFilePath, destFileType.getName(), srcFileType.getName());

                // The destination is deleted only right before the step that needs it gone: deleting
                // it here lost the previous copy when the copy itself then failed.
            }


            // Copy or move source file to dest
            boolean copyFile = !moveFile;

            // If moveFile is true
            if (moveFile) {
                // We first try to rename source file to destination file to save a copy operation in case both source and destination are on the same filesystem
                Logger.logVerbose(LOG_TAG, "Attempting to rename source to destination.");

                // https://cs.android.com/android/platform/superproject/+/android-11.0.0_r3:libcore/ojluni/src/main/java/java/io/UnixFileSystem.java;l=358
                // https://cs.android.com/android/platform/superproject/+/android-11.0.0_r3:libcore/luni/src/main/java/android/system/Os.java;l=512
                // Uses File.getPath() to get the path of source and destination and not the canonical path
                if (!srcFile.renameTo(destFile)) {
                    // If destination directory is a subdirectory of the source directory
                    // Copying is still allowed by copyDirectory() by excluding destination directory files
                    if (srcFileType == FileType.DIRECTORY && destFileCanonicalPath.startsWith(srcFileCanonicalPath + File.separator))
                        return FileUtilsErrno.ERRNO_CANNOT_MOVE_DIRECTORY_TO_SUB_DIRECTORY_OF_ITSELF.getError(label + "source directory", srcFilePath, destFilePath);

                    Logger.logVerbose(LOG_TAG, "Renaming " + label + "source file to destination failed, attempting to copy.");
                    if (destExists && srcFileType != FileType.REGULAR) {
                        // Some filesystems refuse to rename over an existing directory or symlink:
                        // remove it and retry before falling back to a copy. A regular file is
                        // replaced atomically by the copy fallback, so deleting it first would
                        // lose the previous destination if that copy failed.
                        error = FileDelete.deleteFile(label + "destination", destFilePath, true);
                        if (error != null)
                            return error;
                        destExists = false;
                    }
                    copyFile = !srcFile.renameTo(destFile);
                }
            }

            // If moveFile is false or renameTo failed while moving
            if (copyFile) {
                Logger.logVerbose(LOG_TAG, "Attempting to copy source to destination.");

                // Create the dest file parent directory
                error = FileUtils.createParentDirectoryFile(label + "dest file parent", destFilePath);
                if (error != null)
                    return error;

                if (destExists && srcFileType != FileType.REGULAR) {
                    // A directory copy and a symlink both need the entry to be gone first.
                    // Regular files are replaced atomically by copyFileAtomically below.
                    error = FileDelete.deleteFile(label + "destination", destFilePath, true);
                    if (error != null)
                        return error;
                }

                if (srcFileType == FileType.DIRECTORY) {
                    copyDirectory(srcFile, destFile, true);
                } else if (srcFileType == FileType.SYMLINK) {
                    // Recreate the link instead of copying the file it points to, which may live
                    // outside the source tree. The target is used verbatim, so a relative or a
                    // dangling link keeps its meaning.
                    error = FileUtils.createSymlinkFile(label + "dest", Os.readlink(srcFilePath), destFilePath);
                    if (error != null)
                        return error;
                } else {
                    // A regular file is copied beside the destination and renamed over it, so a
                    // failed copy leaves the previous contents in place.
                    copyFileAtomically(srcFile, destFile, true);
                }
            }

            // If source file had to be moved
            if (moveFile) {
                // Delete the source file since copying would have succeeded
                error = FileDelete.deleteFile(label + "source", srcFilePath, true);
                if (error != null)
                    return error;
            }

            Logger.logVerbose(LOG_TAG, mode + " successful.");
        }
        catch (Exception e) {
            return FileUtilsErrno.ERRNO_COPYING_OR_MOVING_FILE_FAILED_WITH_EXCEPTION.getError(e, mode + " " + label + "file", srcFilePath, destFilePath, e.getMessage());
        }

        return null;
    }
    /**
     * The platform calls the directory copy needs to classify and recreate symlinks.
     *
     * The production instance is {@link #SYSTEM_SYMLINK_OPERATIONS}, which uses {@link Os}. The copy
     * logic takes the operations as a parameter so it can be exercised by JVM tests, where
     * {@code android.system.Os} is only a stub. The interface is package-private on purpose: it is
     * a seam for the tests, not part of the library API.
     */
    interface SymlinkOperations {

        /**
         * Get the type of the file at {@code path} without following it if it is a symlink.
         *
         * @param path The {@code path} to classify.
         * @return Returns the {@link FileType} of the file at {@code path} itself.
         */
        @NonNull
        FileType getFileType(@NonNull String path);

        /**
         * Read the target of the symlink at {@code path} without resolving it.
         *
         * @param path The {@code path} of the symlink.
         * @return Returns the target of the symlink, which may be relative or dangling.
         * @throws IOException If the target could not be read.
         */
        @Nullable
        String readlink(@NonNull String path) throws IOException;

        /**
         * Create a symlink at {@code linkPath} that points to {@code target}.
         *
         * @param target The {@code path} the symlink will point to, stored verbatim.
         * @param linkPath The {@code path} at which the symlink will be created.
         * @throws IOException If the symlink could not be created.
         */
        void createSymlink(@NonNull String target, @NonNull String linkPath) throws IOException;

    }

    /** The {@link SymlinkOperations} backed by {@link Os}, used in production. */
    private static final SymlinkOperations SYSTEM_SYMLINK_OPERATIONS = new SymlinkOperations() {
        @NonNull
        @Override
        public FileType getFileType(@NonNull String path) {
            return FileUtils.getFileType(path, false);
        }

        @Nullable
        @Override
        public String readlink(@NonNull String path) throws IOException {
            try {
                return Os.readlink(path);
            } catch (ErrnoException e) {
                throw new IOException("Failed to read the symbolic link at path \"" + path + "\": " + e.getMessage(), e);
            }
        }

        @Override
        public void createSymlink(@NonNull String target, @NonNull String linkPath) throws IOException {
            try {
                Os.symlink(target, linkPath);
            } catch (ErrnoException e) {
                throw new IOException("Failed to create the symbolic link at path \"" + linkPath + "\" to \"" + target + "\": " + e.getMessage(), e);
            }
        }
    };

    /**
     * Copy a directory tree to a new location, merging into an existing destination directory.
     *
     * This replaces commons-io {@code FileUtils.copyDirectory}, whose current releases reference
     * {@code java.nio.file} classes that are unavailable below Android 8. The Android flavor of the
     * app runs on API 23+, so the copy is implemented with {@link java.io} only.
     *
     * Symlinks are recreated and never followed, so a link back to an ancestor cannot recurse
     * forever and a link to a file outside the tree is not dereferenced into a real copy.
     *
     * @param source The directory to copy.
     * @param destination The directory to copy to. If it is inside {@code source}, it is skipped so
     *                    the copy cannot recurse into itself.
     * @param preserveFileDate Whether the source timestamps should be copied to the destination.
     * @throws IOException If a directory or file could not be read, created or written.
     */
    static void copyDirectory(@NonNull File source, @NonNull File destination, boolean preserveFileDate) throws IOException {
        copyDirectory(source, destination, preserveFileDate, SYSTEM_SYMLINK_OPERATIONS);
    }

    /** Copy a directory tree with the given {@link SymlinkOperations}, used by the tests. */
    static void copyDirectory(@NonNull File source, @NonNull File destination, boolean preserveFileDate,
                              @NonNull SymlinkOperations symlinkOperations) throws IOException {
        // Do not resolve a destination symlink: that would copy into its target directory.
        if (symlinkOperations.getFileType(destination.getPath()) == FileType.SYMLINK)
            throw new IOException("Destination directory \"" + destination + "\" is a symbolic link");

        File canonicalSource = source.getCanonicalFile();
        File canonicalDestination = destination.getCanonicalFile();
        if (canonicalSource.equals(canonicalDestination))
            throw new IOException("Source and destination directories are the same: \"" + source + "\"");

        Set<String> visitedDirectoryPaths = new HashSet<>();
        visitedDirectoryPaths.add(canonicalSource.getPath());
        copyDirectoryRecursive(canonicalSource, canonicalDestination, canonicalDestination,
            preserveFileDate, symlinkOperations, visitedDirectoryPaths);
    }

    private static void copyDirectoryRecursive(@NonNull File source, @NonNull File destination,
                                               @NonNull File destinationRoot, boolean preserveFileDate,
                                               @NonNull SymlinkOperations symlinkOperations,
                                               @NonNull Set<String> visitedDirectoryPaths) throws IOException {
        FileType destinationType = symlinkOperations.getFileType(destination.getPath());
        if (destinationType == FileType.SYMLINK)
            throw new IOException("Destination directory \"" + destination + "\" is a symbolic link");
        if (destinationType != FileType.NO_EXIST && destinationType != FileType.DIRECTORY)
            throw new IOException("Destination path \"" + destination + "\" is not a directory");
        if (!destination.exists() && !destination.mkdirs() && !destination.isDirectory())
            throw new IOException("Failed to create directory \"" + destination + "\"");

        File[] files = source.listFiles();
        if (files == null)
            throw new IOException("Failed to list directory \"" + source + "\"");

        for (File file : files) {
            FileType fileType = symlinkOperations.getFileType(file.getPath());
            File destinationFile = new File(destination, file.getName());

            if (fileType == FileType.SYMLINK) {
                // Recreate the link; following it would copy the target and a link back to an
                // ancestor would recurse until the stack is exhausted.
                if (file.getCanonicalFile().equals(destinationRoot))
                    continue;
                copySymlink(file, destinationFile, symlinkOperations);
            } else if (fileType == FileType.DIRECTORY) {
                File canonicalFile = file.getCanonicalFile();
                if (canonicalFile.equals(destinationRoot))
                    continue;
                // Second guard for a cycle that the file type call does not expose, for example a
                // symlinked directory on a filesystem that reports the type of the target.
                if (!visitedDirectoryPaths.add(canonicalFile.getPath()))
                    continue;
                copyDirectoryRecursive(file, destinationFile, destinationRoot, preserveFileDate,
                    symlinkOperations, visitedDirectoryPaths);
            } else {
                // Copy beside the destination and rename over it, so an existing destination
                // symlink is replaced instead of being followed into its target.
                copyFileAtomically(file, destinationFile, preserveFileDate);
            }
        }

        if (preserveFileDate)
            destination.setLastModified(source.lastModified());
    }

    /**
     * Recreate {@code source} as a symlink at {@code destination} without dereferencing it.
     *
     * The target is stored verbatim, so a relative target keeps its meaning and a dangling target
     * stays dangling, as it was in the source tree.
     */
    private static void copySymlink(@NonNull File source, @NonNull File destination,
                                    @NonNull SymlinkOperations symlinkOperations) throws IOException {
        String target = symlinkOperations.readlink(source.getPath());
        if (target == null)
            throw new IOException("Failed to read the target of the symbolic link \"" + source + "\"");

        File parent = destination.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs())
            throw new IOException("Failed to create directory \"" + parent + "\"");

        // A link left by an earlier copy into the same destination must be replaced, since
        // Os.symlink() fails if the path already exists.
        if (!destination.delete() && destination.exists())
            throw new IOException("Unable to replace \"" + destination + "\" with a symbolic link");

        symlinkOperations.createSymlink(target, destination.getPath());
    }

    /**
     * Copy a regular file, optionally preserving its last-modified time.
     *
     * This replaces commons-io {@code FileUtils.copyFile} for the same Android compatibility reason
     * as {@link #copyDirectory(File, File, boolean)}.
     */
    private static void copyFile(@NonNull File source, @NonNull File destination, boolean preserveFileDate) throws IOException {
        if (source.isDirectory())
            throw new IOException("Source \"" + source + "\" is a directory");
        if (source.getCanonicalFile().equals(destination.getCanonicalFile()))
            return;

        File parent = destination.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs())
            throw new IOException("Failed to create directory \"" + parent + "\"");

        try (FileInputStream inputStream = new FileInputStream(source);
             FileOutputStream outputStream = new FileOutputStream(destination)) {
            byte[] buffer = new byte[8192];
            int length;
            while ((length = inputStream.read(buffer)) != -1)
                outputStream.write(buffer, 0, length);
        }

        if (preserveFileDate)
            destination.setLastModified(source.lastModified());
        preserveMode(source, destination);
    }

    /** Copies a regular file beside [destination] and renames it over the destination. */
    private static void copyFileAtomically(@NonNull File source, @NonNull File destination,
                                           boolean preserveFileDate) throws IOException {
        File parent = destination.getAbsoluteFile().getParentFile();
        String prefix = destination.getName();
        if (prefix.length() < 3) prefix = "tmp"; // createTempFile requires 3+ characters.
        File temp = File.createTempFile(prefix, ".tmp", parent);
        try {
            copyFile(source, temp, preserveFileDate);
            if (!temp.renameTo(destination)) {
                // A dangling symlink makes exists() false, but delete() still removes the link.
                if (!destination.delete() && destination.exists())
                    throw new IOException("Unable to replace \"" + destination + "\"");
                if (!temp.renameTo(destination))
                    throw new IOException("Unable to rename \"" + temp + "\" to \"" + destination + "\"");
            }
            temp = null;
        } finally {
            if (temp != null) temp.delete();
        }
    }

    /**
     * Copies the POSIX mode of [source] onto [destination]. Best effort: a filesystem without modes,
     * or a JVM stub for `android.system.Os`, must not fail the copy. Without it a 0600 source became
     * an umask-dependent, possibly world-readable copy.
     */
    private static void preserveMode(@NonNull File source, @NonNull File destination) {
        try {
            int mode = Os.stat(source.getPath()).st_mode;
            Os.chmod(destination.getPath(), mode & 07777);
        } catch (Throwable ignored) {
        }
    }

}

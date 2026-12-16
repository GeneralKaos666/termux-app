package com.termux.shared.file;

import androidx.annotation.NonNull;

import android.system.Os;

import com.termux.shared.data.DataUtils;
import com.termux.shared.errors.Error;
import com.termux.shared.errors.FunctionErrno;
import com.termux.shared.file.filesystem.FileType;
import com.termux.shared.logger.Logger;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.OutputStreamWriter;
import java.io.Serializable;
import java.nio.charset.Charset;

/**
 * Reading and writing of file contents.
 *
 * The {@code LOG_TAG} intentionally keeps the value used by {@link FileUtils}, so the output of an
 * IO operation is unchanged now that the implementation lives here.
 */
public class FileContentIO {

    private static final String LOG_TAG = "FileUtils";

    /**
     * Read a text {@link String} from file at path with a specific {@link Charset} into {@code dataString}.
     *
     * @param label The optional label for file to read. This can optionally be {@code null}.
     * @param filePath The {@code path} for file to read.
     * @param charset The {@link Charset} of the file. If this is {@code null},
     *                then default {@link Charset} will be used.
     * @param dataStringBuilder The {@code StringBuilder} to read data into.
     * @param ignoreNonExistentFile The {@code boolean} that decides if it should be considered an
     *                              error if file to read doesn't exist.
     * @return Returns the {@code error} if reading was not successful, otherwise {@code null}.
     */
    public static Error readTextFromFile(String label, final String filePath, Charset charset, @NonNull final StringBuilder dataStringBuilder, final boolean ignoreNonExistentFile) {
        label = (label == null || label.isEmpty() ? "" : label + " ");
        if (filePath == null || filePath.isEmpty()) return FunctionErrno.ERRNO_NULL_OR_EMPTY_PARAMETER.getError(label + "file path", "readStringFromFile");

        Logger.logVerbose(LOG_TAG, "Reading text from " + label + "file at path \"" + filePath + "\"");

        Error error;

        FileType fileType = FileUtils.getFileType(filePath, false);

        // If file exists but not a regular file
        if (fileType != FileType.NO_EXIST && fileType != FileType.REGULAR) {
            return FileUtilsErrno.ERRNO_NON_REGULAR_FILE_FOUND.getError(label + "file", filePath).setLabel(label + "file");
        }

        // If file does not exist
        if (fileType == FileType.NO_EXIST) {
            // If reading is to be ignored if file does not exist
            if (ignoreNonExistentFile)
                return null;
                // Else return with error
            else {
                label += "file meant to be read";
                return FileUtilsErrno.ERRNO_FILE_NOT_FOUND_AT_PATH.getError(label, filePath).setLabel(label);
            }
        }

        if (charset == null) charset = Charset.defaultCharset();

        // Check if charset is supported
        error = isCharsetSupported(charset);
        if (error != null)
            return error;

        FileInputStream fileInputStream = null;
        BufferedReader bufferedReader = null;
        try {
            // Read text from file
            fileInputStream = new FileInputStream(filePath);
            bufferedReader = new BufferedReader(new InputStreamReader(fileInputStream, charset));

            String receiveString;

            boolean firstLine = true;
            while ((receiveString = bufferedReader.readLine()) != null ) {
                if (!firstLine) dataStringBuilder.append("\n"); else firstLine = false;
                dataStringBuilder.append(receiveString);
            }

            // Only the size: this helper reads key material and property files, which must not
            // reach logcat.
            Logger.logVerbose(LOG_TAG, Logger.getMultiLineLogStringEntry("String length", String.valueOf(dataStringBuilder.length()), "-"));
        } catch (Exception e) {
            return FileUtilsErrno.ERRNO_READING_TEXT_FROM_FILE_FAILED_WITH_EXCEPTION.getError(e, label + "file", filePath, e.getMessage());
        } finally {
            closeCloseable(fileInputStream);
            closeCloseable(bufferedReader);
        }

        return null;
    }

    /**
     * Read a {@link Serializable} object from file at path.
     *
     * @param label The optional label for file to read. This can optionally be {@code null}.
     * @param filePath The {@code path} for file to read.
     * @param readObjectType The {@link Class} of the object.
     * @param ignoreNonExistentFile The {@code boolean} that decides if it should be considered an
     *                              error if file to read doesn't exist.
     * @return Returns a non-null {@link FileUtils.ReadSerializableObjectResult}: on success
     * {@code error} is {@code null} and {@code serializableObject} is set; on failure
     * {@code serializableObject} is {@code null} and {@code error} is set.
     */
    @NonNull
    public static <T extends Serializable> FileUtils.ReadSerializableObjectResult readSerializableObjectFromFile(String label, final String filePath, Class<T> readObjectType, final boolean ignoreNonExistentFile) {
        label = (label == null || label.isEmpty() ? "" : label + " ");
        if (filePath == null || filePath.isEmpty()) return new FileUtils.ReadSerializableObjectResult(FunctionErrno.ERRNO_NULL_OR_EMPTY_PARAMETER.getError(label + "file path", "readSerializableObjectFromFile"), null);

        Logger.logVerbose(LOG_TAG, "Reading serializable object from " + label + "file at path \"" + filePath + "\"");

        T serializableObject;

        FileType fileType = FileUtils.getFileType(filePath, false);

        // If file exists but not a regular file
        if (fileType != FileType.NO_EXIST && fileType != FileType.REGULAR) {
            return new FileUtils.ReadSerializableObjectResult(FileUtilsErrno.ERRNO_NON_REGULAR_FILE_FOUND.getError(label + "file", filePath).setLabel(label + "file"), null);
        }

        // If file does not exist
        if (fileType == FileType.NO_EXIST) {
            // If reading is to be ignored if file does not exist
            if (ignoreNonExistentFile)
                return new FileUtils.ReadSerializableObjectResult(null, null);
                // Else return with error
            else {
                label += "file meant to be read";
                return new FileUtils.ReadSerializableObjectResult(FileUtilsErrno.ERRNO_FILE_NOT_FOUND_AT_PATH.getError(label, filePath).setLabel(label), null);
            }
        }

        FileInputStream fileInputStream = null;
        ObjectInputStream objectInputStream = null;
        try {
            // Read serializable object from file
            fileInputStream = new FileInputStream(filePath);
            objectInputStream = new ObjectInputStream(fileInputStream);
            //serializableObject = (T) objectInputStream.readObject();
            serializableObject = readObjectType.cast(objectInputStream.readObject());

            //Logger.logVerbose(LOG_TAG, Logger.getMultiLineLogStringEntry("String", DataUtils.getTruncatedCommandOutput(dataStringBuilder.toString(), Logger.LOGGER_ENTRY_MAX_SAFE_PAYLOAD, true, false, true), "-"));
        } catch (Exception e) {
            return new FileUtils.ReadSerializableObjectResult(FileUtilsErrno.ERRNO_READING_SERIALIZABLE_OBJECT_TO_FILE_FAILED_WITH_EXCEPTION.getError(e, label + "file", filePath, e.getMessage()), null);
        } finally {
            closeCloseable(fileInputStream);
            closeCloseable(objectInputStream);
        }

        return new FileUtils.ReadSerializableObjectResult(null, serializableObject);
    }

    /**
     * Write text {@code dataString} with a specific {@link Charset} to file at path.
     *
     * @param label The optional label for file to write. This can optionally be {@code null}.
     * @param filePath The {@code path} for file to write.
     * @param charset The {@link Charset} of the {@code dataString}. If this is {@code null},
     *                then default {@link Charset} will be used.
     * @param dataString The data to write to file.
     * @param append The {@code boolean} that decides if file should be appended to or not.
     * @return Returns the {@code error} if writing was not successful, otherwise {@code null}.
     */
    public static Error writeTextToFile(String label, final String filePath, Charset charset, final String dataString, final boolean append) {
        label = (label == null || label.isEmpty() ? "" : label + " ");
        if (filePath == null || filePath.isEmpty()) return FunctionErrno.ERRNO_NULL_OR_EMPTY_PARAMETER.getError(label + "file path", "writeStringToFile");

        // Only the size of the payload is logged, never the payload itself: this helper writes
        // files that hold secrets, like "~/.ssh/authorized_keys" and properties files.
        Logger.logVerbose(LOG_TAG, "Writing text to " + label + "file at path \"" + filePath + "\""
            + " with length " + (dataString != null ? dataString.length() : 0));

        Error error;

        error = preWriteToFile(label, filePath);
        if (error != null)
            return error;

        if (charset == null) charset = Charset.defaultCharset();

        // Check if charset is supported
        error = isCharsetSupported(charset);
        if (error != null)
            return error;

        FileOutputStream fileOutputStream = null;
        BufferedWriter bufferedWriter = null;
        File tempFile = null;
        try {
            // A non-append write goes to a sibling temp file first: opening the target with
            // append=false truncates it, so a later failure would lose the previous contents.
            String writePath = filePath;
            if (!append) {
                File target = new File(filePath);
                // A unique name cannot be pre-created as a symlink, and the rename below replaces
                // the target's mode with the temp file's, so copy the existing mode first.
                tempFile = createSiblingTempFile(target);
                preservePermissions(target, tempFile);
                writePath = tempFile.getPath();
            }

            fileOutputStream = new FileOutputStream(writePath, append);
            bufferedWriter = new BufferedWriter(new OutputStreamWriter(fileOutputStream, charset));

            bufferedWriter.write(dataString);
            bufferedWriter.flush();

            if (!append) {
                // Close before renaming so no descriptor keeps writing into the replaced file.
                closeCloseable(bufferedWriter);
                bufferedWriter = null;
                closeCloseable(fileOutputStream);
                fileOutputStream = null;

                replaceWithTempFile(tempFile, filePath);
                tempFile = null;
            }
        } catch (Exception e) {
            if (tempFile != null) tempFile.delete();
            return FileUtilsErrno.ERRNO_WRITING_TEXT_TO_FILE_FAILED_WITH_EXCEPTION.getError(e, label + "file", filePath, e.getMessage());
        } finally {
            closeCloseable(bufferedWriter);
            closeCloseable(fileOutputStream);
        }

        return null;
    }

    /**
     * Write the {@link Serializable} {@code serializableObject} to file at path.
     *
     * @param label The optional label for file to write. This can optionally be {@code null}.
     * @param filePath The {@code path} for file to write.
     * @param serializableObject The object to write to file.
     * @return Returns the {@code error} if writing was not successful, otherwise {@code null}.
     */
    public static <T extends Serializable> Error writeSerializableObjectToFile(String label, final String filePath, final T serializableObject) {
        label = (label == null || label.isEmpty() ? "" : label + " ");
        if (filePath == null || filePath.isEmpty()) return FunctionErrno.ERRNO_NULL_OR_EMPTY_PARAMETER.getError(label + "file path", "writeSerializableObjectToFile");

        Logger.logVerbose(LOG_TAG, "Writing serializable object to " + label + "file at path \"" + filePath + "\"");

        Error error;

        error = preWriteToFile(label, filePath);
        if (error != null)
            return error;

        FileOutputStream fileOutputStream = null;
        ObjectOutputStream objectOutputStream = null;
        File tempFile = null;
        try {
            // Same temp-then-rename scheme as the text path: a failed write must not leave a
            // truncated object file behind.
            File target = new File(filePath);
            tempFile = createSiblingTempFile(target);
            preservePermissions(target, tempFile);

            fileOutputStream = new FileOutputStream(tempFile);
            objectOutputStream = new ObjectOutputStream(fileOutputStream);

            objectOutputStream.writeObject(serializableObject);
            objectOutputStream.flush();

            // Close outermost first: the object stream writes its trailer through the file stream,
            // so closing the file stream first would fail the write it still needs to make.
            closeCloseable(objectOutputStream);
            objectOutputStream = null;
            closeCloseable(fileOutputStream);
            fileOutputStream = null;

            replaceWithTempFile(tempFile, filePath);
            tempFile = null;
        } catch (Exception e) {
            if (tempFile != null) tempFile.delete();
            return FileUtilsErrno.ERRNO_WRITING_SERIALIZABLE_OBJECT_TO_FILE_FAILED_WITH_EXCEPTION.getError(e, label + "file", filePath, e.getMessage());
        } finally {
            closeCloseable(objectOutputStream);
            closeCloseable(fileOutputStream);
        }

        return null;
    }

    /** Creates a unique sibling temp file for [target], so a pre-created symlink cannot be followed. */
    private static File createSiblingTempFile(File target) throws IOException {
        String prefix = target.getName();
        if (prefix.length() < 3) prefix = "tmp"; // createTempFile requires 3+ characters.
        return File.createTempFile(prefix, ".tmp", target.getAbsoluteFile().getParentFile());
    }

    /** Renames [tempFile] over [filePath], replacing the target that a filesystem refused to replace. */
    private static void replaceWithTempFile(File tempFile, String filePath) throws IOException {
        File target = new File(filePath);
        if (tempFile.renameTo(target)) return;
        // rename(2) replaces atomically on Android; some filesystems refuse to replace, so remove
        // the target and retry once.
        if (target.exists() && !target.delete()) throw new IOException("cannot replace " + filePath);
        if (!tempFile.renameTo(target)) throw new IOException("cannot rename " + tempFile + " to " + filePath);
    }

    /**
     * Copy the POSIX mode of {@code from} onto {@code to} when {@code from} exists.
     *
     * A temp-then-rename write publishes the temp file's mode over the target, so a 0600 file such
     * as "~/.ssh/authorized_keys" would silently become 0644. Best effort: a filesystem without
     * modes must not fail the write.
     */
    private static void preservePermissions(File from, File to) {
        try {
            if (!from.exists()) return;
            int mode = Os.stat(from.getAbsolutePath()).st_mode;
            Os.chmod(to.getAbsolutePath(), mode & 07777);
        } catch (Exception e) {
            Logger.logVerbose(LOG_TAG, "Could not preserve permissions of \"" + from + "\": " + e.getMessage());
        }
    }

    private static Error preWriteToFile(String label, String filePath) {        Error error;

        FileType fileType = FileUtils.getFileType(filePath, false);

        // If file exists but not a regular file
        if (fileType != FileType.NO_EXIST && fileType != FileType.REGULAR) {
            return FileUtilsErrno.ERRNO_NON_REGULAR_FILE_FOUND.getError(label + "file", filePath).setLabel(label + "file");
        }

        // Create the file parent directory
        error = FileUtils.createParentDirectoryFile(label + "file parent", filePath);
        if (error != null)
            return error;

        return null;
    }



    /**
     * Check if a specific {@link Charset} is supported.
     *
     * @param charset The {@link Charset} to check.
     * @return Returns the {@code error} if charset is not supported or failed to check it, otherwise {@code null}.
     */
    public static Error isCharsetSupported(final Charset charset) {
        if (charset == null) return FunctionErrno.ERRNO_NULL_OR_EMPTY_PARAMETER.getError("charset", "isCharsetSupported");

        try {
            if (!Charset.isSupported(charset.name())) {
                return FileUtilsErrno.ERRNO_UNSUPPORTED_CHARSET.getError(charset.name());
            }
        } catch (Exception e) {
            return FileUtilsErrno.ERRNO_CHECKING_IF_CHARSET_SUPPORTED_FAILED.getError(e, charset.name(), e.getMessage());
        }

        return null;
    }



    /**
     * Close a {@link Closeable} object if not {@code null} and ignore any exceptions raised.
     *
     * @param closeable The {@link Closeable} object to close.
     */
    public static void closeCloseable(final Closeable closeable) {
        if (closeable != null) {
            try {
                closeable.close();
            }
            catch (IOException e) {
                // ignore
            }
        }
    }

}

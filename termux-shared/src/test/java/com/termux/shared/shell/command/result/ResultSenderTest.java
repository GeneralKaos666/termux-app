package com.termux.shared.shell.command.result;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.ContextWrapper;

import com.termux.shared.errors.Error;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;

/**
 * JVM tests for the result file basename/suffix validation performed by
 * {@link ResultSender#sendCommandResultDataToDirectory}.
 *
 * {@code unitTests.returnDefaultValues = true} makes {@code Os.lstat} return {@code null}, so
 * {@code FileTypes} degrades to {@code NO_EXIST}. Placing the result directory under an allowed
 * parent makes the directory-containment check pass and return {@code null}, which lets the call
 * reach the basename/suffix validation under test. Assertions use {@link Error#getCode()} rather
 * than filesystem effects.
 */
public class ResultSenderTest {

    private static final int ERRNO_RESULT_FILE_BASENAME_NULL_OR_INVALID = 100;
    private static final int ERRNO_RESULT_FILES_SUFFIX_INVALID = 101;

    @Rule
    public final TemporaryFolder temporaryFolder = new TemporaryFolder();

    private final ContextWrapper context = new ContextWrapper(null);

    private ResultConfig newSingleFileConfig(File resultDir, String basename) {
        ResultConfig resultConfig = new ResultConfig();
        resultConfig.resultDirectoryPath = resultDir.getAbsolutePath();
        resultConfig.resultDirectoryAllowedParentPath = temporaryFolder.getRoot().getAbsolutePath();
        resultConfig.resultSingleFile = true;
        resultConfig.resultFileBasename = basename;
        return resultConfig;
    }

    private ResultConfig newMultiFileConfig(File resultDir, String suffix) {
        ResultConfig resultConfig = new ResultConfig();
        resultConfig.resultDirectoryPath = resultDir.getAbsolutePath();
        resultConfig.resultDirectoryAllowedParentPath = temporaryFolder.getRoot().getAbsolutePath();
        resultConfig.resultSingleFile = false;
        resultConfig.resultFilesSuffix = suffix;
        return resultConfig;
    }

    private Error send(ResultConfig resultConfig) {
        return ResultSender.sendCommandResultDataToDirectory(context, "ResultSenderTest", "test",
            resultConfig, new ResultData(), false);
    }

    private void assertBasenameRejected(String basename) throws Exception {
        File resultDir = temporaryFolder.newFolder("result");
        Error error = send(newSingleFileConfig(resultDir, basename));
        assertNotNull(error);
        assertEquals(ERRNO_RESULT_FILE_BASENAME_NULL_OR_INVALID, error.getCode().intValue());
    }

    @Test
    public void dotBasenameIsRejected() throws Exception {
        assertBasenameRejected(".");
    }

    @Test
    public void dotDotBasenameIsRejected() throws Exception {
        assertBasenameRejected("..");
    }

    @Test
    public void slashBasenameIsRejected() throws Exception {
        assertBasenameRejected("dir/file");
    }

    @Test
    public void emptyBasenameIsRejected() throws Exception {
        assertBasenameRejected("");
    }

    @Test
    public void slashSuffixIsRejected() throws Exception {
        File resultDir = temporaryFolder.newFolder("result");
        Error error = send(newMultiFileConfig(resultDir, "dir/sub"));
        assertNotNull(error);
        assertEquals(ERRNO_RESULT_FILES_SUFFIX_INVALID, error.getCode().intValue());
    }

    @Test
    public void plainBasenameIsAccepted() throws Exception {
        File resultDir = temporaryFolder.newFolder("result");
        Error error = send(newSingleFileConfig(resultDir, "out.txt"));

        // A valid basename clears the 100/101 validation. The subsequent file write may still fail
        // under the JVM with a later filesystem errno, so accept null or any code beyond the checks.
        assertTrue("unexpected validation errno: " + (error == null ? "null" : error.getCode()),
            error == null || error.getCode() > ERRNO_RESULT_FILES_SUFFIX_INVALID);
    }

}

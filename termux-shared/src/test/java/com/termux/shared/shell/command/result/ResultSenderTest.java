package com.termux.shared.shell.command.result;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;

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
 * reach the basename/suffix validation under test. Rejection assertions check the {@link Error#getCode()}
 * and confirm the result directory was never created.
 */
public class ResultSenderTest {

    private static final int ERRNO_BASENAME = ResultSenderErrno.ERROR_RESULT_FILE_BASENAME_NULL_OR_INVALID.getCode();
    private static final int ERRNO_SUFFIX = ResultSenderErrno.ERROR_RESULT_FILES_SUFFIX_INVALID.getCode();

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
        File resultDir = new File(temporaryFolder.getRoot(), "result");
        Error error = send(newSingleFileConfig(resultDir, basename));
        assertNotNull(error);
        assertEquals(ERRNO_BASENAME, error.getCode().intValue());
        assertFalse("a rejected basename must not create the result directory", resultDir.exists());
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
        assertEquals(ERRNO_SUFFIX, error.getCode().intValue());
    }

    @Test
    public void plainBasenameIsNotRejected() throws Exception {
        File resultDir = temporaryFolder.newFolder("result");
        Error error = send(newSingleFileConfig(resultDir, "out.txt"));

        // A valid basename must not produce the 100/101 validation errors. The JVM stubs make the
        // later write stage fail with 200 (ERRNO_CREATING_FILE_FAILED), so acceptance itself cannot
        // be observed here; only the absence of the guard errors distinguishes this case.
        assertNotEquals(ERRNO_BASENAME, error == null ? -1 : error.getCode());
        assertNotEquals(ERRNO_SUFFIX, error == null ? -1 : error.getCode());
    }

}

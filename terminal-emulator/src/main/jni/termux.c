#include <dirent.h>
#include <errno.h>
#include <fcntl.h>
#include <jni.h>
#include <limits.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/wait.h>
#include <termios.h>
#include <unistd.h>

#define TERMUX_UNUSED(x) x __attribute__((__unused__))
#ifdef __APPLE__
# define LACKS_PTSNAME_R
#endif

static int throw_runtime_exception(JNIEnv* env, char const* message)
{
    jclass exClass = (*env)->FindClass(env, "java/lang/RuntimeException");
    // FindClass leaves a pending exception (and NULL) on failure; ThrowNew with a NULL class aborts
    // the VM, so just leave the original exception queued.
    if (!exClass) return -1;
    (*env)->ThrowNew(env, exClass, message);
    (*env)->DeleteLocalRef(env, exClass);
    return -1;
}

/** Frees a NULL-terminated array of malloc'ed strings and the array itself. */
static void free_string_array(char** items)
{
    if (!items) return;
    for (char** item = items; *item; ++item) free(*item);
    free(items);
}

static char* empty_environment[] = { NULL };

/**
 * Format a child failure message before fork. The child may only write prebuilt bytes with
 * write(2); asprintf/perror/fflush are not async-signal-safe.
 */
static char* format_child_error(char const* operation, char const* argument)
{
    size_t operation_length = strlen(operation);
    size_t argument_length = argument ? strlen(argument) : 0;
    size_t size = operation_length + argument_length + 16;
    char* message = (char*) malloc(size);
    if (!message) return NULL;
    if (argument) {
        snprintf(message, size, "%s(\"%s\") failed\n", operation, argument);
    } else {
        snprintf(message, size, "%s() failed\n", operation);
    }
    return message;
}

/**
 * Collect the parent's open descriptors above stderr before fork so the child only has to close
 * numbers from this list. opendir/readdir/atoi/closedir are not async-signal-safe.
 */
static int* collect_child_file_descriptors(int skip_fd, int* out_count)
{
    *out_count = 0;
    DIR* self_dir = opendir("/proc/self/fd");
    if (!self_dir) return NULL;
    int self_dir_fd = dirfd(self_dir);
    int capacity = 32;
    int count = 0;
    int* descriptors = (int*) malloc((size_t) capacity * sizeof(int));
    if (!descriptors) {
        closedir(self_dir);
        return NULL;
    }
    struct dirent* entry;
    while ((entry = readdir(self_dir)) != NULL) {
        char* end = NULL;
        long fd = strtol(entry->d_name, &end, 10);
        if (end == entry->d_name || *end != '\0') continue;
        if (fd <= 2 || fd > INT_MAX) continue;
        if ((int) fd == self_dir_fd || (int) fd == skip_fd) continue;
        if (count == capacity) {
            int new_capacity = capacity * 2;
            int* grown = (int*) realloc(descriptors, (size_t) new_capacity * sizeof(int));
            if (!grown) {
                free(descriptors);
                closedir(self_dir);
                return NULL;
            }
            descriptors = grown;
            capacity = new_capacity;
        }
        descriptors[count++] = (int) fd;
    }
    closedir(self_dir);
    *out_count = count;
    return descriptors;
}

static int create_subprocess(JNIEnv* env,
        char const* cmd,
        char const* cwd,
        char* const argv[],
        char** envp,
        int* pProcessId,
        jint rows,
        jint columns,
        jint cell_width,
        jint cell_height)
{
    int ptm = open("/dev/ptmx", O_RDWR | O_CLOEXEC);
    if (ptm < 0) return throw_runtime_exception(env, "Cannot open /dev/ptmx");

#ifdef LACKS_PTSNAME_R
    char* devname;
#else
    char devname[64];
#endif
    if (grantpt(ptm) || unlockpt(ptm) ||
#ifdef LACKS_PTSNAME_R
            (devname = ptsname(ptm)) == NULL
#else
            ptsname_r(ptm, devname, sizeof(devname))
#endif
       ) {
        close(ptm);
        return throw_runtime_exception(env, "Cannot grantpt()/unlockpt()/ptsname_r() on /dev/ptmx");
    }

    // Enable UTF-8 mode and disable flow control to prevent Ctrl+S from locking up the display.
    struct termios tios;
    if (tcgetattr(ptm, &tios) == 0) {
        tios.c_iflag |= IUTF8;
        tios.c_iflag &= ~(IXON | IXOFF);
        tcsetattr(ptm, TCSANOW, &tios);
    }

    /** Set initial winsize. */
    struct winsize sz = { .ws_row = (unsigned short) rows, .ws_col = (unsigned short) columns, .ws_xpixel = (unsigned short) (columns * cell_width), .ws_ypixel = (unsigned short) (rows * cell_height)};
    ioctl(ptm, TIOCSWINSZ, &sz);

    // Prepare everything the child needs before fork so its post-fork path only uses
    // async-signal-safe calls and prebuilt data.
    char* chdir_error_message = format_child_error("chdir", cwd);
    size_t chdir_error_length = chdir_error_message ? strlen(chdir_error_message) : 0;
    char* exec_error_message = format_child_error("exec", cmd);
    size_t exec_error_length = exec_error_message ? strlen(exec_error_message) : 0;

    int child_fd_count = 0;
    int* child_fds = collect_child_file_descriptors(ptm, &child_fd_count);

    pid_t pid = fork();
    if (pid < 0) {
        free(child_fds);
        free(chdir_error_message);
        free(exec_error_message);
        close(ptm);
        return throw_runtime_exception(env, "Fork failed");
    } else if (pid > 0) {
        free(child_fds);
        free(chdir_error_message);
        free(exec_error_message);
        *pProcessId = (int) pid;
        return ptm;
    } else {
        // Only async-signal-safe calls and _exit(1) are allowed after fork. Nothing here may
        // allocate, take locks, or call stdio/exit helpers shared with the parent's other threads.
        sigset_t signals_to_unblock;
        sigfillset(&signals_to_unblock);
        sigprocmask(SIG_UNBLOCK, &signals_to_unblock, 0);

        close(ptm);
        setsid();

        int pts = open(devname, O_RDWR);
        if (pts < 0) _exit(1);

        if (dup2(pts, STDIN_FILENO) < 0 ||
            dup2(pts, STDOUT_FILENO) < 0 ||
            dup2(pts, STDERR_FILENO) < 0) {
            _exit(1);
        }
        if (pts > STDERR_FILENO) close(pts);

        for (int i = 0; i < child_fd_count; ++i) close(child_fds[i]);

        environ = envp ? envp : empty_environment;
        if (chdir(cwd) != 0) {
            if (chdir_error_message) {
                ssize_t ignored = write(STDERR_FILENO, chdir_error_message, chdir_error_length);
                (void) ignored;
            }
            _exit(1);
        }
        execvp(cmd, argv);
        if (exec_error_message) {
            ssize_t ignored = write(STDERR_FILENO, exec_error_message, exec_error_length);
            (void) ignored;
        }
        _exit(1);
    }
}

JNIEXPORT jint JNICALL Java_com_termux_terminal_JNI_createSubprocess(
        JNIEnv* env,
        jclass TERMUX_UNUSED(clazz),
        jstring cmd,
        jstring cwd,
        jobjectArray args,
        jobjectArray envVars,
        jintArray processIdArray,
        jint rows,
        jint columns,
        jint cell_width,
        jint cell_height)
{
    if (!cmd || !cwd) {
        return throw_runtime_exception(env, "cmd and cwd must not be null");
    }

    jsize size = args ? (*env)->GetArrayLength(env, args) : 0;
    char** argv = NULL;
    if (size > 0) {
        argv = (char**) calloc((size_t) size + 1, sizeof(char*));
        if (!argv) return throw_runtime_exception(env, "Couldn't allocate argv array");
        for (int i = 0; i < size; ++i) {
            jstring arg_java_string = (jstring) (*env)->GetObjectArrayElement(env, args, i);
            if (!arg_java_string) {
                free_string_array(argv);
                return throw_runtime_exception(env, "GetObjectArrayElement() failed for argv");
            }
            char const* arg_utf8 = (*env)->GetStringUTFChars(env, arg_java_string, NULL);
            if (!arg_utf8) {
                (*env)->DeleteLocalRef(env, arg_java_string);
                free_string_array(argv);
                return throw_runtime_exception(env, "GetStringUTFChars() failed for argv");
            }
            argv[i] = strdup(arg_utf8);
            (*env)->ReleaseStringUTFChars(env, arg_java_string, arg_utf8);
            (*env)->DeleteLocalRef(env, arg_java_string);
            if (!argv[i]) {
                free_string_array(argv);
                return throw_runtime_exception(env, "strdup() failed for argv");
            }
        }
    }

    size = envVars ? (*env)->GetArrayLength(env, envVars) : 0;
    char** envp = NULL;
    if (size > 0) {
        envp = (char**) calloc((size_t) size + 1, sizeof(char*));
        if (!envp) {
            free_string_array(argv);
            return throw_runtime_exception(env, "malloc() for envp array failed");
        }
        for (int i = 0; i < size; ++i) {
            jstring env_java_string = (jstring) (*env)->GetObjectArrayElement(env, envVars, i);
            if (!env_java_string) {
                free_string_array(argv);
                free_string_array(envp);
                return throw_runtime_exception(env, "GetObjectArrayElement() failed for env");
            }
            char const* env_utf8 = (*env)->GetStringUTFChars(env, env_java_string, 0);
            if (!env_utf8) {
                (*env)->DeleteLocalRef(env, env_java_string);
                free_string_array(argv);
                free_string_array(envp);
                return throw_runtime_exception(env, "GetStringUTFChars() failed for env");
            }
            envp[i] = strdup(env_utf8);
            (*env)->ReleaseStringUTFChars(env, env_java_string, env_utf8);
            (*env)->DeleteLocalRef(env, env_java_string);
            if (!envp[i]) {
                free_string_array(argv);
                free_string_array(envp);
                return throw_runtime_exception(env, "strdup() failed for env");
            }
        }
    }

    int procId = 0;
    char const* cmd_cwd = (*env)->GetStringUTFChars(env, cwd, NULL);
    char const* cmd_utf8 = (*env)->GetStringUTFChars(env, cmd, NULL);
    if (!cmd_cwd || !cmd_utf8) {
        if (cmd_cwd) (*env)->ReleaseStringUTFChars(env, cwd, cmd_cwd);
        if (cmd_utf8) (*env)->ReleaseStringUTFChars(env, cmd, cmd_utf8);
        free_string_array(argv);
        free_string_array(envp);
        return throw_runtime_exception(env, "GetStringUTFChars() failed for cmd/cwd");
    }
    int ptm = create_subprocess(env, cmd_utf8, cmd_cwd, argv, envp, &procId, rows, columns, cell_width, cell_height);
    (*env)->ReleaseStringUTFChars(env, cwd, cmd_cwd);
    (*env)->ReleaseStringUTFChars(env, cmd, cmd_utf8);

    free_string_array(argv);
    free_string_array(envp);

    if (ptm < 0) return ptm;

    int* pProcId = (int*) (*env)->GetPrimitiveArrayCritical(env, processIdArray, NULL);
    if (!pProcId) {
        // The child is already running and reading the pty. Reap it instead of leaking an orphan
        // shell that nobody can reach once the master is closed.
        if (procId > 0) {
            kill(procId, SIGKILL);
            waitpid(procId, NULL, 0);
        }
        close(ptm);
        return throw_runtime_exception(env, "JNI call GetPrimitiveArrayCritical(processIdArray, &isCopy) failed");
    }

    *pProcId = procId;
    (*env)->ReleasePrimitiveArrayCritical(env, processIdArray, pProcId, 0);

    return ptm;
}

JNIEXPORT void JNICALL Java_com_termux_terminal_JNI_setPtyWindowSize(JNIEnv* TERMUX_UNUSED(env), jclass TERMUX_UNUSED(clazz), jint fd, jint rows, jint cols, jint cell_width, jint cell_height)
{
    struct winsize sz = { .ws_row = (unsigned short) rows, .ws_col = (unsigned short) cols, .ws_xpixel = (unsigned short) (cols * cell_width), .ws_ypixel = (unsigned short) (rows * cell_height) };
    ioctl(fd, TIOCSWINSZ, &sz);
}

JNIEXPORT void JNICALL Java_com_termux_terminal_JNI_setPtyUTF8Mode(JNIEnv* TERMUX_UNUSED(env), jclass TERMUX_UNUSED(clazz), jint fd)
{
    struct termios tios;
    if (tcgetattr(fd, &tios) != 0) return;
    if ((tios.c_iflag & IUTF8) == 0) {
        tios.c_iflag |= IUTF8;
        tcsetattr(fd, TCSANOW, &tios);
    }
}

JNIEXPORT jint JNICALL Java_com_termux_terminal_JNI_waitFor(JNIEnv* TERMUX_UNUSED(env), jclass TERMUX_UNUSED(clazz), jint pid)
{
    int status;
    while (waitpid(pid, &status, 0) == -1) {
        // A signal delivered to this thread interrupts the syscall and is retried; a real failure
        // reports -1001, a sentinel the Java caller prints as a wait failure instead of a signal.
        if (errno != EINTR) return -1001;
    }
    if (WIFEXITED(status)) {
        return WEXITSTATUS(status);
    } else if (WIFSIGNALED(status)) {
        return -WTERMSIG(status);
    } else {
        // Should never happen - waitpid(2) says "One of the first three macros will evaluate to a non-zero (true) value".
        return 0;
    }
}

JNIEXPORT void JNICALL Java_com_termux_terminal_JNI_close(JNIEnv* TERMUX_UNUSED(env), jclass TERMUX_UNUSED(clazz), jint fileDescriptor)
{
    close(fileDescriptor);
}

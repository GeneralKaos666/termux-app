# Local socket migration design

**Status:** **dropped 2026-12-09.** The candidate is invalid for this app: `LocalServerSocket` has
no public constructor that listens on a filesystem path, and `LocalServerSocket(String)` defaults to
`Namespace.ABSTRACT`, while the app's am socket is `.../termux-am/am.sock`. `LocalSocket.listen()`
is not public, so bind-to-filesystem plus listen is unreachable without JNI or hidden API. The
shipped JNI accept/stop/shutdown fixes stay. **Decision owner:** maintainer.

## Problem

`termux-shared` runs its own Unix-socket stack: 450 lines of Java over 603 lines of JNI in
`src/main/cpp/local-socket.cpp`. It carries fd bookkeeping, timeouts, deadlines, a peer-credential
read and an accept loop. Four review findings came from that state machine (the accept loop, the
stop/restart path, the fd reported by `available()`, and the swallowed exceptions), and the JNI
`shutdown(fd, SHUT_RDWR)` wake-up is still missing.

## Candidate

`android.net.LocalSocket` / `android.net.LocalServerSocket` with
`LocalSocketAddress(name, Namespace.ABSTRACT)`:

| Need | Framework API | Notes |
|---|---|---|
| Abstract-namespace listen | `LocalServerSocket(LocalSocketAddress)` | same namespace the app uses today |
| Accept | `accept()` | blocking; `setSoTimeout(ms)` makes it throw `SocketTimeoutException`, so a poll loop with deadline is possible without a signal |
| Peer uid | `getPeerCredentials()` (API 21+) | returns a `Credentials`; the uid check stays identical |
| Read/write | `getInputStream` / `getOutputStream` | replaces the hand-rolled `SocketInputStream`/`SocketOutputStream` |
| Close while blocked | `close()` | **unverified on Android**: must be device-tested (D-56) — this is the reason the current code cannot close the wake-up gap without JNI |
| Timeouts | `setSoTimeout`, and a wall-clock deadline kept in the facade | matches today's `LocalSocketRunConfig.deadline` |
| Error codes | map `IOException` to the existing `LocalSocketErrno` values | no public number changes |

## Shape

Keep the public facade exactly as it is — `LocalSocketManager`, `LocalSocketRunConfig`,
`LocalServerSocket`, `LocalClientSocket`, `ILocalSocketManager`,
`LocalSocketManagerClientBase`. Replace the bodies with framework calls; keep `local-socket.cpp`
only for anything the framework cannot do (today: nothing proven). Every `LocalSocketErrno` value
stays, so callers and logs do not change.

Migration is behind the existing `SocketOps` seam: add a `FrameworkSocketOps` next to
`DefaultSocketOps`, select it with a build flag, and keep the JNI implementation until D-56 passes.

## Device checks (D-56)

1. **Peer uid** — a client from the same uid is accepted; a client from a different uid is rejected
   with the existing disallowed-client path.
2. **Close while blocked** — `stop()` returns and the listener ends; repeat 20 times with no fd growth.
3. **Accept timeout** — a zero-client server with `setSoTimeout` fires the timeout error, not a spin.
4. **Result frame** — `am force-stop com.example.nonexistent` returns one frame with exit 1 (the D-54
   round-trip).
5. **fds** — `ls /proc/$(pidof com.termux)/fd | wc -l` stable across 20 start/stop cycles.

## Risks

- `close()` may not wake `accept()` on every Android version (needs D-56.2); if it does not, keep the
  JNI `shutdown` from C2 as the wake-up and use the framework only for peer creds and I/O.
- `LocalSocket` streams are not `java.nio`; confirm no `java.nio.file` reference creeps into
  `:termux-shared` (the module is `java.io`-only below API 26).
- Behaviour of `setSoTimeout` on `accept()` differs from the JNI read timeouts; the facade must map
  the timeout to the existing errno so callers do not see a new failure mode.

## Rollback

Keep `DefaultSocketOps` (JNI) compiled and selectable. The migration ships as a facade swap, so one
build flag returns to the current implementation without a public API change.

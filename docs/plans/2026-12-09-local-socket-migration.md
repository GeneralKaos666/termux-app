# Local Socket Migration Implementation Plan — dropped 2026-12-09

> **Dropped.** Do not execute. The framework candidate cannot listen on the app's filesystem socket
> with public API; see the spec status. The shipped JNI accept/stop/shutdown fixes stay.

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the hand-rolled JNI fd state machine in `:termux-shared` with the Android framework
`LocalSocket`/`LocalServerSocket` behind the unchanged `LocalSocketManager` facade, proving parity with
the D-56 device checks.

**Architecture:** A `FrameworkSocketOps` implementation of the existing package-private `SocketOps`
seam, selected by a build flag while `DefaultSocketOps` (JNI) stays compiled and default. The facade,
`LocalSocketRunConfig`, `LocalClientSocket` and every errno stay identical, so no caller changes.
Device checks gate the flag flip; the JNI implementation is deleted only after they pass.

**Tech Stack:** Java 17-style `:termux-shared` (Kotlin-free, `java.io`), `android.net.LocalSocket`,
`android.net.LocalServerSocket`, `android.net.Credentials`, Robolectric/JVM where seams allow.

**Spec:** `docs/specs/2026-12-09-local-socket-migration-design.md`

## Global Constraints

- `:termux-shared` stays Kotlin-free and free of `java.nio.file` (min API 26 story).
- Public signatures of `LocalSocketManager`, `LocalServerSocket`, `LocalClientSocket`,
  `ILocalSocketManager`, `LocalSocketManagerClientBase`, `LocalSocketRunConfig`, `PeerCred` and every
  `LocalSocketErrno` constant do not change.
- `./gradlew :termux-shared:test` stays green; `./gradlew test` stays green.
- Commit types: Added/Changed/Deprecated/Removed/Fixed/Security. Every commit GPG-signed.
- Device work uses NX769J / API 36 (or the arm64 emulator) with the CI arm64 debug APK.

## Review Focus

1. A peer from a different uid that the JNI `SO_PEERCRED` check rejects but `getPeerCredentials()`
   accepts (or the reverse) — a security regression, not a bug report.
2. `close()` not waking a blocked `accept()` on some Android versions, leaving a live listener.
3. Timeout semantics: `setSoTimeout` throws `SocketTimeoutException`, the JNI read timeout returns an
   errno; a caller that catches only `LocalSocketErrno` must not hang.
4. Abstract-namespace path encoding differences (`LocalSocketAddress` takes a String name, the JNI
   takes a NUL-prefixed byte path).
5. `java.nio` leaking in through framework streams.

## Task 1: Add the framework ops behind the seam

**Files:**
- Create: `termux-shared/src/main/java/com/termux/shared/net/socket/local/FrameworkSocketOps.java`
- Modify: `LocalServerSocket.java` (ops selection), `LocalSocketManager.java` (library load only for JNI ops)
- Test: `termux-shared/src/test/java/com/termux/shared/net/socket/local/FrameworkSocketOpsTest.java` (create)

**Interfaces:**
- `final class FrameworkSocketOps implements LocalServerSocket.SocketOps` with the same five methods.
- A package-private static selector `SocketOps defaultOps()` reading a system property
  `termux.localSocket.framework` (default `"false"`), so a device test can flip it without a rebuild.

- [ ] **Step 1: Write the failing test** — `abstractAddressKeepsTheLeadingNul` (the run config's
  abstract path is turned into the same socket name the JNI uses) and `timeoutMapsToTheTimeoutErrno`
  (a fake accept that times out returns the existing `ERRNO_ACCEPT_CLIENT_SOCKET_TIMEOUT_*` value).
- [ ] **Step 2: Watch it fail** — `./gradlew :termux-shared:test --tests "*FrameworkSocketOpsTest*"`.
- [ ] **Step 3: Implement** `createServerSocket`, `accept`, `getPeerCred`, `closeSocket`,
  `shutdown` over `LocalServerSocket`/`LocalSocket`/`Credentials`, mapping every `IOException` to the
  matching `LocalSocketErrno`.
- [ ] **Step 4: Run** — `./gradlew :termux-shared:test` green.
- [ ] **Step 5: Commit** — `Added(termux-shared): Add a framework LocalSocket implementation behind the seam`.

## Task 2: Prove the facade on the JVM

**Files:**
- Modify: `termux-shared/src/test/java/com/termux/shared/net/socket/local/LocalServerSocketLoopTest.java`
- Test: `LocalClientSocketFdTest`, `AmSocketServerResultTest` (must keep passing under both ops)

- [ ] **Step 1: Parameterise** the existing loop tests over `DefaultSocketOps` (fake) and
  `FrameworkSocketOps` (fake-backed), so the loop policy is identical for both.
- [ ] **Step 2: Run** — `./gradlew :termux-shared:test`.
- [ ] **Step 3: Commit** — `Changed(termux-shared): Exercise the accept loop against both socket implementations`.

## Task 3: Device parity pass (D-56)

**Files:**
- Modify: `docs/ledger/manual-checks.md` (new `D-56` section)
- No production change.

- [ ] **Step 1: Install** the CI arm64 debug APK on NX769J / API 36.
- [ ] **Step 2: Run D-56.1 peer uid** — the `am` round-trip works (same uid); a client from another
  uid is rejected through `onDisallowedClientConnected`.
- [ ] **Step 3: Run D-56.2 stop while blocked** — `stop()` returns and the listener ends; repeat 20
  times; `ls /proc/$(pidof com.termux)/fd | wc -l` does not grow.
- [ ] **Step 4: Run D-56.3 timeout** — a server with no client reports the timeout errno, not a spin.
- [ ] **Step 5: Run D-56.4 result frame** — `am force-stop com.example.nonexistent` returns one frame
  with exit 1.
- [ ] **Step 6: Record** every row with the build tag; commit `Changed(docs): Record the D-56 device pass`.

## Task 4: Flip the default

**Files:**
- Modify: `LocalServerSocket.java` (selector default), `LocalSocketManager.java`
- Test: existing suites.

- [ ] **Step 1: Flip** `defaultOps()` to `FrameworkSocketOps` and keep the JNI one selectable through
  the property for one release.
- [ ] **Step 2: Run** `./gradlew test` and the D-56 pass again.
- [ ] **Step 3: Commit** — `Changed(termux-shared): Use the framework LocalSocket by default`.

## Task 5: Remove the JNI stack

**Files:**
- Delete: `termux-shared/src/main/cpp/local-socket.cpp` (and its `Android.mk` entry)
- Delete: `DefaultSocketOps`, native declarations in `LocalSocketManager`
- Modify: `docs/ledger/outstanding-work.md`

- [ ] **Step 1: Prove nothing references it** — grep `local-socket`, `DefaultSocketOps`,
  `createServerSocketNative`.
- [ ] **Step 2: Delete and build** — `./gradlew :termux-shared:test` and a CI APK build.
- [ ] **Step 3: Commit** — `Removed(termux-shared): Delete the JNI local socket implementation`.

## Execution notes

- Tasks 1–2 are device-free. Task 3 needs the phone. Tasks 4–5 must not start before Task 3 passes:
  flipping the default without the device run is the exact risk this plan exists to avoid.
- If Task 3 fails on close-while-blocked, keep the JNI `shutdown` (already shipped) and stop at
  Task 2 — the framework path would then own only peer creds and I/O.

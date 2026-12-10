#!/usr/bin/env bash
# The `status` command must still answer when the free-space probe fails: a device without storage
# access has to be reported as `storage_access:false`, not as a crash with no output.

test_status_reports_without_free_space() {
    setup_sandbox
    trap teardown_sandbox EXIT

    # A `df` that cannot read the root, like an app without the storage grant.
    cat > "$SANDBOX/shims/df" <<'EOF'
#!/usr/bin/env bash
echo "df: permission denied" >&2
exit 1
EOF
    chmod +x "$SANDBOX/shims/df"

    local out rc=0
    out=$(bash "$SCRIPT" status --json 2>&1) || rc=$?

    [ "$rc" -eq 0 ] || fail "status exited $rc: $out"
    case $out in
        *'"free_space":0'*) ;;
        *) fail "status did not report free_space 0: $out" ;;
    esac
    case $out in
        *'"backups":'*) ;;
        *) fail "status did not report a backup count: $out" ;;
    esac
}

test_status_reports_missing_storage_access() {
    setup_sandbox
    trap teardown_sandbox EXIT

    # A root whose parent cannot be written is the "no storage grant" case.
    export TERMUX_BACKUP_ROOT=/proc/termux-backup-unreachable
    local out
    out=$(bash "$SCRIPT" status --json)

    case $out in
        *'"storage_access":false'*) ;;
        *) fail "unreachable root was not reported inaccessible: $out" ;;
    esac
    case $out in
        *'"writable":false'*) ;;
        *) fail "unreachable root was not reported unwritable: $out" ;;
    esac
}

test_status_reports_writable_root() {
    setup_sandbox
    trap teardown_sandbox EXIT

    local out
    out=$(bash "$SCRIPT" status --json)

    case $out in
        *'"writable":true'*) ;;
        *) fail "writable root was not reported writable: $out" ;;
    esac
    case $out in
        *'"storage_access":true'*) ;;
        *) fail "writable root was not reported accessible: $out" ;;
    esac
}

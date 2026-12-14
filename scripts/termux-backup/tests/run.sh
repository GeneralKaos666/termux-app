#!/usr/bin/env bash
# Runs every test_* function defined by the *_test.sh files.
set -euo pipefail

TESTS_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
# shellcheck source=tests/harness.sh
source "$TESTS_DIR/harness.sh"
export SCRIPT_DIR="$REPO_ROOT/scripts/termux-backup"

for test_file in "$TESTS_DIR"/*_test.sh; do
    [ -e "$test_file" ] || continue
    # shellcheck disable=SC1090
    source "$test_file"
done

count=0
failed=0
output_dir=$(mktemp -d "${TMPDIR:-/tmp}/termux-backup-tests.XXXXXX")
trap 'rm -rf "$output_dir"' EXIT
mapfile -t test_names < <(declare -F | awk '{print $3}' | grep '^test_' || true)
for name in "${test_names[@]}"; do
    [ -n "$name" ] || continue
    count=$((count + 1))
    # Keep each test's output so a failure reports the assertion message instead of nothing.
    output_file="$output_dir/$name.log"
    if ( set -euo pipefail; "$name" ) >"$output_file" 2>&1; then
        printf '%s: PASS\n' "$name"
    else
        printf '%s: FAIL\n' "$name"
        sed 's/^/    /' "$output_file"
        failed=$((failed + 1))
    fi
done

if [ "$failed" -ne 0 ]; then
    printf '%s cases, %s failed\n' "$count" "$failed"
    exit 1
fi
printf '%s passed\n' "$count"

#!/usr/bin/env bash
# Checks ensure-kafka.sh against a stand-in `docker`, so the rules that keep the broker alive are verified without a daemon:
#   bash Devops/Jenkins-files/realboom/Production/scripts/ensure-kafka.test.sh
set -euo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

# The stand-in: records every call; `inspect` answers with $STUB_STATE (empty = no such container); `exec` (the probe)
# answers with $STUB_PROBE_OK (1 = broker answers).
cat >"$WORK/docker" <<'STUB'
#!/usr/bin/env bash
echo "$*" >>"$STUB_LOG"
case "$1" in
    inspect)
        if [ -z "${STUB_STATE:-}" ]; then exit 1; fi
        echo "$STUB_STATE"
        ;;
    exec)
        [ "${STUB_PROBE_OK:-1}" = "1" ] || exit 1
        ;;
esac
exit 0
STUB
chmod +x "$WORK/docker"

failures=0

# run_case <name> <state> <probe_ok> <expected exit> <calls that must appear...> -- <calls that must NOT appear...>
run_case() {
    local name="$1" state="$2" probe="$3" want_exit="$4"
    shift 4
    local must=() mustnt=() seen_sep=0
    for arg in "$@"; do
        if [ "$arg" = "--" ]; then seen_sep=1; continue; fi
        if [ "$seen_sep" = 0 ]; then must+=("$arg"); else mustnt+=("$arg"); fi
    done

    : >"$WORK/log"
    local code=0
    STUB_LOG="$WORK/log" STUB_STATE="$state" STUB_PROBE_OK="$probe" KAFKA_WAIT_SECONDS=0 \
        KAFKA_LOCK_FILE="$WORK/lock" PATH="$WORK:$PATH" bash "$HERE/ensure-kafka.sh" >"$WORK/out" 2>&1 || code=$?

    local ok=1
    [ "$code" = "$want_exit" ] || { echo "  exit was $code, wanted $want_exit"; ok=0; }
    for call in "${must[@]:-}"; do
        [ -z "$call" ] && continue
        grep -q -- "$call" "$WORK/log" || { echo "  expected a docker call matching: $call"; ok=0; }
    done
    for call in "${mustnt[@]:-}"; do
        [ -z "$call" ] && continue
        ! grep -q -- "$call" "$WORK/log" || { echo "  must NOT call docker: $call"; ok=0; }
    done
    if [ "$ok" = 1 ]; then echo "ok   - $name"; else echo "FAIL - $name"; failures=$((failures + 1)); fi
}

run_case "creates the broker when there is none" "" 1 0 \
    "^run -d --name realboom-prod-kafka" "^network connect" -- "^rm "
run_case "starts a stopped broker instead of deleting it" "exited" 1 0 \
    "^start realboom-prod-kafka" -- "^rm " "^run "
run_case "leaves a running broker alone" "running" 1 0 \
    "^network connect" -- "^rm " "^run " "^start "
run_case "leaves a restarting broker alone" "restarting" 1 0 \
    -- "^rm " "^run " "^start "
run_case "resumes a paused broker" "paused" 1 0 \
    "^unpause realboom-prod-kafka" -- "^rm " "^run "
run_case "replaces only a dead leftover" "dead" 1 0 \
    "^rm -f realboom-prod-kafka" "^run -d" --
run_case "replaces a broker that never started" "created" 1 0 \
    "^rm -f realboom-prod-kafka" "^run -d" --
run_case "attaches the broker to the platform network" "running" 1 0 \
    "^network connect realboom-prod-network realboom-prod-kafka" --
run_case "fails, showing the broker log, when it never answers" "running" 0 1 \
    "^logs --tail 50 realboom-prod-kafka" -- "^rm "

if [ "$failures" -ne 0 ]; then
    echo "$failures case(s) failed" >&2
    exit 1
fi
echo "all cases passed"

#!/usr/bin/env bash
# Runs a JMeter plan headless and writes the HTML dashboard.
#   qa-load/run-load.sh uam-login            # defaults: localhost:9103, 20 users, 2 minutes
#   USERS=50 DURATION=300 HOST=qa-uam.example.com PORT=443 PROTOCOL=https qa-load/run-load.sh uam-login
# Needs JMeter 5.6+ on PATH (jmeter -v). Keep USERS modest when the system under test runs on the same machine.
set -euo pipefail
plan="${1:?usage: run-load.sh <plan-name>   (a file in qa-load/jmeter without .jmx)}"
here="$(cd "$(dirname "$0")" && pwd)"
out="$here/results/${plan}_$(date +%Y%m%d_%H%M%S)"
mkdir -p "$out"

jmeter -n -t "$here/jmeter/${plan}.jmx" \
  -Jhost="${HOST:-localhost}" -Jport="${PORT:-9103}" -Jprotocol="${PROTOCOL:-http}" \
  -Jusers="${USERS:-20}" -Jramp="${RAMP:-30}" -Jduration="${DURATION:-120}" \
  -l "$out/results.jtl" -e -o "$out/dashboard"

echo "Dashboard: $out/dashboard/index.html"

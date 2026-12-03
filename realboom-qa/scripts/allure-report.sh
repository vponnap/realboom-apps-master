#!/bin/sh
# Builds the Allure HTML report (steps, screenshots, timings) of the last test run and, when asked, copies it to a folder that a web
# server publishes. Needs Java on PATH (the Jenkins agent has it) and, the first time, internet access to Maven Central.
#
#   sh scripts/allure-report.sh            writes build/allure-report/index.html
#
# Environment (all optional):
#   ALLURE_VERSION   Allure command line version (default 2.29.0, the version the tests are built with)
#   ALLURE_HOME      where the downloaded command line is kept between builds (default $HOME/.cache/realboom-allure)
#   REPORT_DIR       a folder the web server publishes: the report is also copied to $REPORT_DIR/$TEST_ENV/$BUILD_NUMBER/
#                    and the folders of older builds are removed, keeping the newest REPORT_KEEP (default 30)
#   TEST_ENV, BUILD_NUMBER   used for the folder name (default local / 0)
set -eu

VERSION="${ALLURE_VERSION:-2.29.0}"
HOME_DIR="${ALLURE_HOME:-${HOME:-/tmp}/.cache/realboom-allure}"
RESULTS="build/allure-results"
OUT="build/allure-report"
CLI="$HOME_DIR/allure-$VERSION/bin/allure"

if [ ! -d "$RESULTS" ] || [ -z "$(ls -A "$RESULTS" 2>/dev/null)" ]; then
    echo "allure-report: no results in $RESULTS (run the tests first)" >&2
    exit 2
fi

if [ ! -x "$CLI" ]; then
    echo "allure-report: downloading Allure $VERSION"
    mkdir -p "$HOME_DIR"
    ZIP="$HOME_DIR/allure-commandline-$VERSION.zip"
    curl -fsSL -o "$ZIP" "https://repo.maven.apache.org/maven2/io/qameta/allure/allure-commandline/$VERSION/allure-commandline-$VERSION.zip"
    if command -v unzip >/dev/null 2>&1; then
        unzip -q -o "$ZIP" -d "$HOME_DIR"
    else
        (cd "$HOME_DIR" && jar xf "$ZIP")   # the JDK can unpack a zip too
    fi
    chmod +x "$CLI"
fi

"$CLI" generate "$RESULTS" --clean -o "$OUT"
echo "allure-report: report written to $OUT/index.html"

if [ -n "${REPORT_DIR:-}" ]; then
    TARGET="$REPORT_DIR/${TEST_ENV:-local}/${BUILD_NUMBER:-0}"
    rm -rf "$TARGET"
    mkdir -p "$TARGET"
    cp -R "$OUT"/. "$TARGET"/
    echo "allure-report: copied to $TARGET"
    # Keep only the newest builds of this environment, so the disk does not fill up.
    KEEP="${REPORT_KEEP:-30}"
    ls -1 "$REPORT_DIR/${TEST_ENV:-local}" | grep -E '^[0-9]+$' | sort -n | head -n "-$KEEP" | while read -r old; do
        rm -rf "$REPORT_DIR/${TEST_ENV:-local}/$old"
    done
fi

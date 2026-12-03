#!/usr/bin/env bash
# Runs Rider_SearchSync once and translates its exit code. Meant for Jenkins and for operators; the Kubernetes CronJobs run the
# image directly and read the pod's exit code.
#
#   scripts/run-sync.sh --job=uam-user-mongo --mode=INCREMENTAL
#   SYNC_IMAGE=registry/railcab-search-sync:1.4 scripts/run-sync.sh --job=dms-document-mongo --mode=FULL --dry-run
#
# Environment: ELASTICSEARCH_URL, SEARCHSYNC_DB_URL/USER/PASSWORD and the connection variables of the jobs (README). Provide them
# from the Jenkins credentials store or the shell, never on the command line (they would appear in process lists and logs).
#   SYNC_IMAGE   run through `docker run` with this image (otherwise `java -jar $SYNC_JAR`)
#   SYNC_JAR     path of the boot jar (default build/libs/realboom-search-sync-0.0.1.jar)
#   SYNC_DRIVERS directory of extra JDBC driver jars (default ./drivers when present)
#
# Exit code: the code of the sync (0 ok, 1 failed, 2 invalid, 3 rejected records, 4 safety abort, 5 parity mismatch).
set -uo pipefail

# Only launch options of the service are accepted, and only plain characters in their values, so a job parameter coming from a
# CI form cannot inject anything into the command line.
for arg in "$@"; do
  case "$arg" in
    --job=*|--mode=*|--from=*|--to=*|--tenant=*|--run-key=*)
      value="${arg#*=}"
      if [[ ! "$value" =~ ^[A-Za-z0-9_.:,+-]+$ ]]; then
        echo "run-sync: refusing argument with unexpected characters: ${arg%%=*}" >&2
        exit 2
      fi ;;
    --dry-run|--confirm|--list-jobs) ;;
    *) echo "run-sync: unknown argument ${arg%%=*}" >&2; exit 2 ;;
  esac
done

if [[ -n "${SYNC_IMAGE:-}" ]]; then
  docker run --rm \
    -e ELASTICSEARCH_URL -e ELASTICSEARCH_USERNAME -e ELASTICSEARCH_PASSWORD -e SEARCH_INDEX_NAME \
    -e SEARCHSYNC_DB_URL -e SEARCHSYNC_DB_USER -e SEARCHSYNC_DB_PASSWORD -e OTLP_METRICS_ENDPOINT \
    -e UAM_MONGODB_URI -e UAM_MONGODB_DATABASE -e UAM_POSTGRES_URL -e UAM_POSTGRES_USERNAME -e UAM_POSTGRES_PASSWORD \
    -e DMS_MONGO_URI -e DMS_POSTGRES_JDBC_URL -e DMS_POSTGRES_USERNAME -e DMS_POSTGRES_PASSWORD \
    -e NMS_MONGO_URI -e NMS_DB_URL -e NMS_DB_USER -e NMS_DB_PASSWORD \
    -e MATRIMONY_MONGODB_URI -e MATRIMONY_SQL_URL -e MATRIMONY_SQL_USERNAME -e MATRIMONY_SQL_PASSWORD \
    ${SYNC_DRIVERS:+-v "$SYNC_DRIVERS":/app/drivers:ro} \
    "$SYNC_IMAGE" "$@"
  code=$?
else
  jar="${SYNC_JAR:-build/libs/realboom-search-sync-0.0.1.jar}"
  drivers="${SYNC_DRIVERS:-./drivers}"
  java ${JAVA_OPTS:--XX:MaxRAMPercentage=55.0 -XX:+ExitOnOutOfMemoryError} -Dloader.path="$drivers" -jar "$jar" "$@"
  code=$?
fi

case "$code" in
  0) echo "run-sync: completed" ;;
  1) echo "run-sync: FAILED (infrastructure or index error). Read the log line with run=<id>; re-run with the same --run-key=<id> to resume." >&2 ;;
  2) echo "run-sync: INVALID job or options; nothing was read or written." >&2 ;;
  3) echo "run-sync: finished with REJECTED records: select * from searchsync_rejected where run_id = '<id>'." >&2 ;;
  4) echo "run-sync: SAFETY ABORT (reconcile over its limit, or not confirmed); nothing was deleted." >&2 ;;
  5) echo "run-sync: PARITY mismatch between the sampled source rows and the index." >&2 ;;
  *) echo "run-sync: exit code $code" >&2 ;;
esac
exit "$code"

#!/usr/bin/env bash
# Makes sure the shared single-node Kafka broker exists, is running, is on the platform network and answers.
#
# Used by the Production pipelines of every service that needs Kafka (NMS, RideService, DispatchService, WalletService), so
# there is ONE definition of the broker instead of a copy in each Jenkinsfile.
#
# Why this is not what the pipelines used to do: each copy ran `docker rm -f <broker>` whenever the broker was not RUNNING
# (`docker ps -q` hides stopped containers). A broker that was only stopped or restarting was therefore deleted and re-created,
# and when that re-create failed (port or memory pressure, image pull) the broker was simply gone: NMS then died at start-up
# with "No resolvable bootstrap urls", UAM's circuit to NMS opened and sign-up codes were dropped. Two pipelines starting
# together could also delete the broker the other had just created. This script
#   - never removes a broker that exists (only a "dead" / never-started leftover, which can never run, is replaced),
#   - starts a stopped one, wakes a paused one, and leaves one that is restarting alone,
#   - allows one pipeline at a time to touch the broker (flock),
#   - waits until the broker answers, and fails with its log when it does not.
#
# Settings (environment, all optional): DOCKER_NETWORK, KAFKA_CONTAINER_NAME, KAFKA_HOST_PORT, KAFKA_IMAGE,
# KAFKA_WAIT_SECONDS, KAFKA_LOCK_FILE.
set -euo pipefail

NETWORK="${DOCKER_NETWORK:-realboom-prod-network}"
NAME="${KAFKA_CONTAINER_NAME:-realboom-prod-kafka}"
HOST_PORT="${KAFKA_HOST_PORT:-9093}"
IMAGE="${KAFKA_IMAGE:-apache/kafka:3.7.0}"
WAIT_SECONDS="${KAFKA_WAIT_SECONDS:-90}"
LOCK_FILE="${KAFKA_LOCK_FILE:-/tmp/${NAME}.ensure.lock}"
PROBE="/opt/kafka/bin/kafka-broker-api-versions.sh --bootstrap-server localhost:9092"

log() { echo "[ensure-kafka] $*"; }

# One pipeline at a time. Without flock (not expected on the Jenkins host) the script still runs, it just cannot serialise.
if command -v flock >/dev/null 2>&1; then
    exec 9>"$LOCK_FILE"
    if ! flock -w 300 9; then
        log "another pipeline held the Kafka lock for 5 minutes; giving up" >&2
        exit 1
    fi
else
    log "flock is not available: concurrent pipelines are not serialised"
fi

create_broker() {
    log "creating $NAME ($IMAGE) on $NETWORK"
    docker run -d \
        --name "$NAME" \
        --network "$NETWORK" \
        -p "${HOST_PORT}:9092" \
        --memory=1g --memory-swap=1g \
        --restart unless-stopped \
        --health-cmd "$PROBE" --health-interval 30s --health-timeout 20s --health-retries 3 --health-start-period 60s \
        -e KAFKA_HEAP_OPTS="-Xms512m -Xmx512m" \
        -e KAFKA_NODE_ID=1 \
        -e KAFKA_PROCESS_ROLES=broker,controller \
        -e KAFKA_CONTROLLER_LISTENER_NAMES=CONTROLLER \
        -e KAFKA_LISTENERS=PLAINTEXT://:9092,CONTROLLER://:9093 \
        -e KAFKA_ADVERTISED_LISTENERS="PLAINTEXT://${NAME}:9092" \
        -e KAFKA_LISTENER_SECURITY_PROTOCOL_MAP=CONTROLLER:PLAINTEXT,PLAINTEXT:PLAINTEXT \
        -e KAFKA_CONTROLLER_QUORUM_VOTERS="1@${NAME}:9093" \
        -e KAFKA_INTER_BROKER_LISTENER_NAME=PLAINTEXT \
        -e KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR=1 \
        -e KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR=1 \
        -e KAFKA_TRANSACTION_STATE_LOG_MIN_ISR=1 \
        -e KAFKA_GROUP_INITIAL_REBALANCE_DELAY_MS=0 \
        "$IMAGE"
}

docker network create "$NETWORK" >/dev/null 2>&1 || true

state="$(docker inspect -f '{{.State.Status}}' "$NAME" 2>/dev/null || true)"
case "$state" in
    "")
        create_broker
        ;;
    dead | created)
        # Never ran or cannot run: the only state in which an existing container is replaced.
        log "$NAME is '$state'; replacing it"
        docker rm -f "$NAME" >/dev/null
        create_broker
        ;;
    running | restarting)
        log "$NAME is $state; leaving it as it is"
        ;;
    paused)
        log "$NAME is paused; resuming it"
        docker unpause "$NAME" >/dev/null
        ;;
    *)
        log "$NAME is '$state'; starting it"
        docker start "$NAME" >/dev/null
        ;;
esac

# A broker on another network cannot be resolved by name from the services ("No resolvable bootstrap urls").
docker network connect "$NETWORK" "$NAME" >/dev/null 2>&1 || true

# shellcheck disable=SC2086 # PROBE is a command line on purpose
waited=0
until docker exec "$NAME" $PROBE >/dev/null 2>&1; do
    if [ "$waited" -ge "$WAIT_SECONDS" ]; then
        log "$NAME is not answering after ${WAIT_SECONDS}s" >&2
        docker logs --tail 50 "$NAME" >&2 || true
        exit 1
    fi
    sleep 2
    waited=$((waited + 2))
done
log "$NAME is up and answering"

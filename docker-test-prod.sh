# (c) Copyright 2026 by Muczynski
#!/bin/bash

# docker-test-prod.sh
# Builds and runs the app Docker image on this machine, connected to the
# production Postgres database on the OCI VM (database "library" in the
# shared postgres container). Does not start a local PostgreSQL container
# and does not stop local-db.
#
# An SSH tunnel forwards 127.0.0.1:15432 to the postgres container. The app
# container reaches that tunnel through host.docker.internal. Hibernate
# ddl-auto stays "update", so startup can take an exclusive lock on the book
# table, the same as a production start.
#
# Required:
#   DB_PASSWORD   password of the postgres role (POSTGRES_PASSWORD on the VM)
#
# Optional:
#   OCI_HOST            SSH host, default oci
#   LIBRARY_DB_PORT     local tunnel port, default 15432
#   OLLAMA_BASE_URL     default http://ollama-lines:11434
#
#   --detach   start the app in the background and return once it answers
#   --stop     stop the application container and the tunnel this script opened
#   --quiet    less build logging

set -euo pipefail

QUIET=false
DETACH=false
STOP=false
while [[ $# -gt 0 ]]; do
  case $1 in
    -quiet|--quiet)
      QUIET=true
      shift
      ;;
    --detach)
      DETACH=true
      shift
      ;;
    --stop)
      STOP=true
      shift
      ;;
    *)
      echo "Unknown option: $1" >&2
      echo "Usage: $0 [--quiet] [--detach|--stop]" >&2
      exit 1
      ;;
  esac
done

log() {
  if [ "$QUIET" = false ]; then
    echo "$@"
  fi
}

ROOT=$(cd "$(dirname "$0")" && pwd)
cd "$ROOT"
TUNNEL_PID_FILE="$ROOT/tmp/library-oci-db-tunnel.pid"
OCI_HOST="${OCI_HOST:-oci}"
LOCAL_PORT="${LIBRARY_DB_PORT:-15432}"
IMAGE_TAG="${IMAGE_TAG:-library:oci-dev}"
HANDOFF=false

stop_stack() {
  docker stop application >/dev/null 2>&1 || true
  if [ -f "$TUNNEL_PID_FILE" ]; then
    local pid
    pid=$(cat "$TUNNEL_PID_FILE" 2>/dev/null || true)
    if [ -n "${pid:-}" ]; then
      kill "$pid" >/dev/null 2>&1 || true
      wait "$pid" 2>/dev/null || true
    fi
    rm -f "$TUNNEL_PID_FILE"
  fi
}

if [ "$STOP" = true ]; then
  stop_stack
  exit 0
fi

if [ -z "${DB_PASSWORD:-}" ]; then
  echo "Error: Missing DB_PASSWORD environment variable." >&2
  exit 1
fi

if ! command -v ssh >/dev/null 2>&1; then
  echo "Error: ssh is required to reach the OCI Postgres container." >&2
  exit 1
fi

if ss -tuln | grep -q ":8080 "; then
  echo "Error: Port 8080 is already in use." >&2
  exit 1
fi

if docker ps -a --format '{{.Names}}' | grep -qx application; then
  echo "Error: A container named 'application' already exists. Stop it before running this script." >&2
  exit 1
fi

if ss -tuln | grep -q ":${LOCAL_PORT} "; then
  echo "Error: Port ${LOCAL_PORT} is already in use." >&2
  exit 1
fi

cleanup() {
  if [ "$HANDOFF" = true ]; then
    return
  fi
  stop_stack
}
trap cleanup EXIT

log "Creating Docker network 'app-network'..."
docker network create app-network >/dev/null 2>&1 || log "Docker network 'app-network' already exists."

log "Building React frontend..."
./build-frontend.sh

log "Building Spring Boot JAR..."
./gradlew clean build -x test

log "Building Docker image ${IMAGE_TAG}..."
docker build -t "$IMAGE_TAG" .

log "Looking up the OCI postgres container..."
PG_IP=$(ssh -o BatchMode=yes -o ConnectTimeout=20 "$OCI_HOST" \
  "docker inspect -f '{{with index .NetworkSettings.Networks \"oci-pg\"}}{{.IPAddress}}{{end}}' postgres")
if [ -z "$PG_IP" ]; then
  echo "Error: Could not read the postgres container address on ${OCI_HOST} (network oci-pg)." >&2
  exit 1
fi

mkdir -p "$ROOT/tmp"
log "Opening SSH tunnel 127.0.0.1:${LOCAL_PORT} -> ${PG_IP}:5432..."
nohup ssh -o BatchMode=yes -o ExitOnForwardFailure=yes -o ConnectTimeout=20 \
  -N -L "127.0.0.1:${LOCAL_PORT}:${PG_IP}:5432" "$OCI_HOST" >/dev/null 2>&1 &
TUNNEL_PID=$!
echo "$TUNNEL_PID" > "$TUNNEL_PID_FILE"

TUNNEL_READY=false
for _ in $(seq 1 50); do
  if python3 -c "import socket; s=socket.create_connection(('127.0.0.1', ${LOCAL_PORT}), 2); s.close()" 2>/dev/null; then
    TUNNEL_READY=true
    break
  fi
  if ! kill -0 "$TUNNEL_PID" 2>/dev/null; then
    echo "Error: SSH tunnel to ${OCI_HOST} exited." >&2
    exit 1
  fi
  sleep 0.2
done
if [ "$TUNNEL_READY" != true ]; then
  echo "Error: SSH tunnel did not open ${LOCAL_PORT}." >&2
  exit 1
fi

RUN_FLAGS=(--rm --name application -p 8080:8080 --network app-network --add-host=host.docker.internal:host-gateway)
if [ "$DETACH" = true ]; then
  RUN_FLAGS=(-d "${RUN_FLAGS[@]}")
fi

log "Running ${IMAGE_TAG} on http://localhost:8080 against the OCI library database..."
log "Startup can take an exclusive lock on the book table."
docker run "${RUN_FLAGS[@]}" \
  -e PORT=8080 \
  -e DB_NAME=library \
  -e DB_PASSWORD="$DB_PASSWORD" \
  -e SPRING_PROFILES_ACTIVE=prod \
  -e SPRING_DATASOURCE_URL="jdbc:postgresql://host.docker.internal:${LOCAL_PORT}/library?sslmode=disable" \
  -e SPRING_DATASOURCE_USERNAME=postgres \
  -e SPRING_DATASOURCE_PASSWORD="$DB_PASSWORD" \
  -e OLLAMA_BASE_URL="${OLLAMA_BASE_URL:-http://ollama-lines:11434}" \
  -e APP_ENV=production \
  -e APP_EXTERNAL_BASE_URL=http://localhost:8080 \
  "$IMAGE_TAG"

if [ "$DETACH" != true ]; then
  exit 0
fi

log "Waiting for the app to answer..."
APP_READY=false
for _ in $(seq 1 180); do
  if python3 -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8080/api/books/count', timeout=3).read()" >/dev/null 2>&1; then
    APP_READY=true
    break
  fi
  if ! docker ps --format '{{.Names}}' | grep -qx application; then
    echo "Error: The application container exited." >&2
    docker logs application 2>&1 | tail -40 || true
    exit 1
  fi
  sleep 2
done
if [ "$APP_READY" != true ]; then
  echo "Error: The app did not answer on port 8080." >&2
  docker logs application 2>&1 | tail -40 || true
  exit 1
fi

HANDOFF=true
log "App is up. The tunnel stays open until ./docker-test-prod.sh --stop"

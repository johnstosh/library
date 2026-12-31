# (c) Copyright 2026 by Muczynski
#!/bin/bash

# docker-test-prod.sh
# Builds and runs the app Docker image on this machine, connected to the
# production Postgres database on the OCI VM (database "library" in the
# shared postgres container). Does not start a local PostgreSQL container
# and does not stop local-db.
#
# An SSH tunnel forwards 127.0.0.1:15432 and the Docker bridge address
# (what host.docker.internal resolves to) to the postgres container. The app
# container is on app-network, so it cannot open the host's 127.0.0.1.
# Hibernate ddl-auto stays "update", so startup can take an exclusive lock
# on the book table, the same as a production start.
#
# The app logs in as the postgres role. POSTGRES_PASSWORD is used when it is
# set. Otherwise the password is read from oci/.env on the VM. The shell's
# DB_PASSWORD is the old Cloud SQL password and is not sent to this database.
#
# Optional:
#   OCI_HOST            SSH host, default oci
#   LIBRARY_DB_PORT     local tunnel port, default 15432
#   OLLAMA_BASE_URL     default http://ollama-lines:11434
#
#   --detach    start the app in the background and return once it answers
#   --stop      stop the application container and the tunnel this script opened
#   --no-build  reuse an existing IMAGE_TAG (default library:oci-dev)
#   --quiet     less build logging

set -euo pipefail

QUIET=false
DETACH=false
STOP=false
NO_BUILD=false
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
    --no-build)
      NO_BUILD=true
      shift
      ;;
    *)
      echo "Unknown option: $1" >&2
      echo "Usage: $0 [--quiet] [--no-build] [--detach|--stop]" >&2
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
  docker rm application >/dev/null 2>&1 || true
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

load_db_password() {
  if [ -n "${POSTGRES_PASSWORD:-}" ]; then
    DB_PASSWORD="$POSTGRES_PASSWORD"
    export DB_PASSWORD
    return
  fi
  local remote
  remote=$(ssh -o BatchMode=yes -o ConnectTimeout=20 "$OCI_HOST" python3 - <<'PY'
from pathlib import Path
path = Path("/opt/apps/library/oci/.env")
if not path.is_file():
    raise SystemExit(0)
for line in path.read_text().splitlines():
    if line.startswith("DB_PASSWORD="):
        print(line.split("=", 1)[1], end="")
        break
PY
) || true
  if [ -z "$remote" ]; then
    echo "Error: Could not read the OCI Postgres password from ${OCI_HOST}:/opt/apps/library/oci/.env." >&2
    echo "Set POSTGRES_PASSWORD to the shared Postgres password and run this again." >&2
    exit 1
  fi
  DB_PASSWORD="$remote"
  export DB_PASSWORD
}

if ! command -v ssh >/dev/null 2>&1; then
  echo "Error: ssh is required to reach the OCI Postgres container." >&2
  exit 1
fi

load_db_password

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

if [ "$NO_BUILD" = true ]; then
  if ! docker image inspect "$IMAGE_TAG" >/dev/null 2>&1; then
    echo "Error: Docker image ${IMAGE_TAG} does not exist. Run without --no-build." >&2
    exit 1
  fi
  log "Using existing image ${IMAGE_TAG}."
else
  log "Building React frontend..."
  ./build-frontend.sh

  log "Building Spring Boot JAR..."
  ./gradlew clean build -x test

  log "Building Docker image ${IMAGE_TAG}..."
  docker build -t "$IMAGE_TAG" .
fi

# host.docker.internal is the default bridge (docker0), including for a
# container attached only to app-network. The tunnel must listen there.
HOST_GATEWAY=$(docker network inspect bridge --format '{{range .IPAM.Config}}{{.Gateway}}{{end}}')
if [ -z "$HOST_GATEWAY" ]; then
  echo "Error: Could not read the Docker bridge gateway." >&2
  exit 1
fi

log "Looking up the OCI postgres container..."
PG_IP=$(ssh -o BatchMode=yes -o ConnectTimeout=20 "$OCI_HOST" \
  "docker inspect -f '{{with index .NetworkSettings.Networks \"oci-pg\"}}{{.IPAddress}}{{end}}' postgres")
if [ -z "$PG_IP" ]; then
  echo "Error: Could not read the postgres container address on ${OCI_HOST} (network oci-pg)." >&2
  exit 1
fi

mkdir -p "$ROOT/tmp"
log "Opening SSH tunnel 127.0.0.1:${LOCAL_PORT} and ${HOST_GATEWAY}:${LOCAL_PORT} -> ${PG_IP}:5432..."
nohup ssh -o BatchMode=yes -o ExitOnForwardFailure=yes -o ConnectTimeout=20 \
  -N \
  -L "127.0.0.1:${LOCAL_PORT}:${PG_IP}:5432" \
  -L "${HOST_GATEWAY}:${LOCAL_PORT}:${PG_IP}:5432" \
  "$OCI_HOST" >/dev/null 2>&1 &
TUNNEL_PID=$!
echo "$TUNNEL_PID" > "$TUNNEL_PID_FILE"

TUNNEL_READY=false
for _ in $(seq 1 50); do
  if python3 -c "import socket
port=${LOCAL_PORT}
for host in ('127.0.0.1', '${HOST_GATEWAY}'):
    s=socket.create_connection((host, port), 2); s.close()" 2>/dev/null; then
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

# Detach keeps the stopped container so a startup failure still has logs.
# --rm would delete it before "docker logs application" can run.
RUN_FLAGS=(--name application -p 8080:8080 --network app-network --add-host=host.docker.internal:host-gateway)
if [ "$DETACH" = true ]; then
  RUN_FLAGS=(-d "${RUN_FLAGS[@]}")
else
  RUN_FLAGS=(--rm "${RUN_FLAGS[@]}")
fi

APP_ENV_FLAGS=(
  -e PORT=8080
  -e DB_NAME=library
  -e DB_PASSWORD="$DB_PASSWORD"
  -e SPRING_PROFILES_ACTIVE=prod
  -e SPRING_DATASOURCE_URL="jdbc:postgresql://host.docker.internal:${LOCAL_PORT}/library?sslmode=disable"
  -e SPRING_DATASOURCE_USERNAME=postgres
  -e SPRING_DATASOURCE_PASSWORD="$DB_PASSWORD"
  -e OLLAMA_BASE_URL="${OLLAMA_BASE_URL:-http://ollama-lines:11434}"
  -e APP_ENV=production
  -e APP_EXTERNAL_BASE_URL=http://localhost:8080
)

log "Running ${IMAGE_TAG} on http://localhost:8080 against the OCI library database..."
log "Startup can take an exclusive lock on the book table."
if [ "$DETACH" = true ]; then
  docker run "${RUN_FLAGS[@]}" "${APP_ENV_FLAGS[@]}" "$IMAGE_TAG" >/dev/null
else
  docker run "${RUN_FLAGS[@]}" "${APP_ENV_FLAGS[@]}" "$IMAGE_TAG"
fi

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
    if docker ps -a --format '{{.Names}}' | grep -qx application; then
      docker logs application 2>&1 | tail -n 80 || true
    else
      echo "The container was removed before its logs could be read." >&2
    fi
    exit 1
  fi
  sleep 2
done
if [ "$APP_READY" != true ]; then
  echo "Error: The app did not answer on port 8080." >&2
  if docker ps -a --format '{{.Names}}' | grep -qx application; then
    docker logs application 2>&1 | tail -n 80 || true
  fi
  exit 1
fi

HANDOFF=true
log "App is up. The tunnel stays open until ./docker-test-prod.sh --stop"

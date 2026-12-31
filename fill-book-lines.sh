# (c) Copyright 2026 by Muczynski
#!/bin/bash

# fill-book-lines.sh [--skip N] [--limit M]
# On this machine, starts qwen3.5:4b under Ollama and the library app against
# the OCI Postgres database, then fills literature titles that have a free-text
# link and no ecclesiastical approvals, first line, or last line.
# Reuses the library:oci-dev image when it already exists. Delete that image
# to build a new one.
#
# The list comes from GET /api/books/filtered-summaries. Each title is read
# with POST /api/books/{id}/fill-lines/start and stored with
# PATCH /api/books/{id}/lines, which updates only those columns.
# The script prints the title when it starts and the stored result after the
# PATCH succeeds. --skip drops the first N matches (default 0). --limit
# processes that many after the skip (default all).
#
# Leaves the application container, the database tunnel, the ollama-lines
# container, and local-db running when this script stops.
#
# The database password comes from POSTGRES_PASSWORD, or from oci/.env on
# the VM. The shell's DB_PASSWORD is the old Cloud SQL password.
#
# Librarian login (plain password, sent as SHA-256):
#   LIBRARIAN_PASSWORD   used when set
#   OWNER_PASSWORD       used when LIBRARIAN_PASSWORD is blank
#
# Optional:
#   LIBRARIAN_USERNAME   default librarian
#   BASE_URL             default http://localhost:8080
#   OCI_HOST             passed through to docker-test-prod.sh

set -euo pipefail

usage() {
  echo "Usage: $0 [--skip N] [--limit M]"
}

SKIP=0
LIMIT=""
while [[ $# -gt 0 ]]; do
  case $1 in
    --skip)
      if [[ $# -lt 2 ]]; then
        echo "Error: --skip needs a number." >&2
        exit 1
      fi
      SKIP=$2
      shift 2
      ;;
    --limit)
      if [[ $# -lt 2 ]]; then
        echo "Error: --limit needs a number." >&2
        exit 1
      fi
      LIMIT=$2
      shift 2
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      usage >&2
      exit 1
      ;;
  esac
done

if ! [[ "$SKIP" =~ ^[0-9]+$ ]]; then
  echo "Error: --skip must be a whole number." >&2
  exit 1
fi
if [ -n "$LIMIT" ] && ! [[ "$LIMIT" =~ ^[0-9]+$ ]]; then
  echo "Error: --limit must be a whole number." >&2
  exit 1
fi
if [ -z "${LIBRARIAN_PASSWORD:-}" ]; then
  if [ -z "${OWNER_PASSWORD:-}" ]; then
    echo "Error: LIBRARIAN_PASSWORD is blank and OWNER_PASSWORD is blank." >&2
    exit 1
  fi
  export LIBRARIAN_PASSWORD="$OWNER_PASSWORD"
fi

ROOT=$(cd "$(dirname "$0")" && pwd)
cd "$ROOT"
mkdir -p "$ROOT/tmp"
PULL_PID=""

cleanup() {
  status=$?
  if [ -n "$PULL_PID" ] && kill -0 "$PULL_PID" >/dev/null 2>&1; then
    kill "$PULL_PID" >/dev/null 2>&1 || true
  fi
  exit "$status"
}
trap cleanup EXIT

log() {
  echo "$@"
}

log "Starting Ollama (qwen3.5:4b) on the app-network..."
docker network create app-network >/dev/null 2>&1 || true
if docker ps -a --format '{{.Names}}' | grep -qx ollama-lines; then
  docker start ollama-lines >/dev/null
  if ! docker inspect -f '{{json .NetworkSettings.Networks}}' ollama-lines | grep -q '"app-network"'; then
    docker network connect app-network ollama-lines
  fi
else
  docker run -d --name ollama-lines --network app-network \
    -v ollama-lines-models:/root/.ollama \
    -e OLLAMA_KEEP_ALIVE=30m \
    -e OLLAMA_MAX_LOADED_MODELS=1 \
    -e OLLAMA_NUM_PARALLEL=1 \
    ollama/ollama >/dev/null
fi

(
  ready=false
  for _ in $(seq 1 90); do
    if docker exec ollama-lines ollama list >/dev/null 2>&1; then
      ready=true
      break
    fi
    sleep 1
  done
  if [ "$ready" != true ]; then
    echo "Ollama did not answer." >&2
    exit 1
  fi
  if ! docker exec ollama-lines ollama show qwen3.5:4b >/dev/null 2>&1; then
    docker exec ollama-lines ollama pull qwen3.5:4b
  fi
) >"$ROOT/tmp/ollama-pull.log" 2>&1 &
PULL_PID=$!

export OLLAMA_BASE_URL="${OLLAMA_BASE_URL:-http://ollama-lines:11434}"
PROD_ARGS=(--detach)
if docker image inspect "${IMAGE_TAG:-library:oci-dev}" >/dev/null 2>&1; then
  PROD_ARGS+=(--no-build)
fi
"$ROOT/docker-test-prod.sh" "${PROD_ARGS[@]}"

wait "$PULL_PID"

export FILL_SKIP="$SKIP"
export FILL_LIMIT="$LIMIT"
export BASE_URL="${BASE_URL:-http://localhost:8080}"
export LIBRARIAN_USERNAME="${LIBRARIAN_USERNAME:-librarian}"
export PYTHONUNBUFFERED=1

python3 - <<'PY'
# (c) Copyright 2026 by Muczynski
import hashlib
import json
import os
import socket
import sys
import time
import urllib.error
import urllib.request

BASE = os.environ.get("BASE_URL", "http://localhost:8080").rstrip("/")
USERNAME = os.environ.get("LIBRARIAN_USERNAME", "librarian")
PASSWORD = os.environ["LIBRARIAN_PASSWORD"]
SKIP = int(os.environ.get("FILL_SKIP", "0"))
RAW_LIMIT = os.environ.get("FILL_LIMIT", "")
LIMIT = None if RAW_LIMIT == "" else int(RAW_LIMIT)
JOB_TIMEOUT = 60 * 60
POLL_SECONDS = 3


class Client:
    def __init__(self):
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor())

    def request(self, method, path, body=None, timeout=60):
        data = None if body is None else json.dumps(body).encode()
        req = urllib.request.Request(BASE + path, data=data, method=method)
        if body is not None:
            req.add_header("Content-Type", "application/json")
        try:
            with self.opener.open(req, timeout=timeout) as resp:
                return resp.status, resp.read().decode()
        except urllib.error.HTTPError as exc:
            return exc.code, exc.read().decode(errors="replace")
        except (urllib.error.URLError, TimeoutError, socket.timeout) as exc:
            reason = exc.reason if isinstance(exc, urllib.error.URLError) else exc
            return 0, str(reason)

    def login(self):
        digest = hashlib.sha256(PASSWORD.encode()).hexdigest()
        status, raw = self.request("POST", "/api/auth/login", {
            "username": USERNAME,
            "password": digest,
        }, timeout=30)
        if status != 200:
            sys.stderr.write("Login failed: HTTP %s\n" % status)
            sys.exit(1)


def one_line(value):
    if value is None or str(value).strip() == "":
        return "blank"
    text = str(value).replace("\r", " ").replace("\n", " ").strip()
    if len(text) > 180:
        return text[:177] + "..."
    return text


def approval_text(rows):
    if not rows:
        return "blank"
    parts = []
    for row in rows:
        kind = (row or {}).get("type") or "approval"
        date = (row or {}).get("date")
        parts.append("%s %s" % (kind, date) if date else kind)
    return ", ".join(parts)


def say(text):
    print(text, flush=True)


def matches(client):
    path = (
        "/api/books/filtered-summaries?freeText=true&itemType=literature"
        "&noEcclesiasticalApprovals=true&noIncipit=true&noExplicit=true"
    )
    status, raw = client.request("GET", path, timeout=180)
    if status == 401:
        client.login()
        status, raw = client.request("GET", path, timeout=180)
    if status != 200:
        sys.stderr.write("Could not list titles: HTTP %s\n" % status)
        sys.exit(1)
    rows = json.loads(raw)
    return [int(row["id"]) for row in rows]


def title_of(client, book_id):
    status, raw = client.request("GET", "/api/books/%s" % book_id, timeout=60)
    if status != 200:
        return "(title %s)" % book_id
    try:
        body = json.loads(raw)
    except json.JSONDecodeError:
        return "(title %s)" % book_id
    return body.get("title") or "(no title)"


def run_job(client, book_id):
    status, raw = client.request("POST", "/api/books/%s/fill-lines/start" % book_id, {}, timeout=60)
    if status == 401:
        client.login()
        status, raw = client.request("POST", "/api/books/%s/fill-lines/start" % book_id, {}, timeout=60)
    if status not in (200, 202):
        return None, "HTTP %s %s" % (status, one_line(raw))
    try:
        job = json.loads(raw)
    except json.JSONDecodeError:
        return None, "The job did not start"
    job_id = job.get("jobId")
    if not job_id:
        return None, "The job did not start"
    deadline = time.time() + JOB_TIMEOUT
    while time.time() < deadline:
        if job.get("status") == "SUCCEEDED":
            return job.get("result") or {}, None
        if job.get("status") == "FAILED":
            return None, job.get("error") or "The model did not answer"
        time.sleep(POLL_SECONDS)
        status, raw = client.request("GET", "/api/grok-jobs/%s" % job_id, timeout=30)
        if status == 401:
            client.login()
            continue
        if status != 200:
            continue
        try:
            job = json.loads(raw)
        except json.JSONDecodeError:
            continue
    return None, "The reading took longer than 60 minutes"


def store(client, book_id, reading):
    body = {
        "openingKnown": bool(reading.get("openingKnown")),
        "endingKnown": bool(reading.get("endingKnown")),
        "incipit": reading.get("incipit"),
        "firstLineLocation": reading.get("firstLineLocation"),
        "explicit": reading.get("explicit"),
        "ecclesiasticalApprovals": reading.get("ecclesiasticalApprovals"),
    }
    status, raw = client.request("PATCH", "/api/books/%s/lines" % book_id, body, timeout=60)
    if status == 401:
        client.login()
        status, raw = client.request("PATCH", "/api/books/%s/lines" % book_id, body, timeout=60)
    if status != 200:
        return None, "HTTP %s %s" % (status, one_line(raw))
    try:
        return json.loads(raw), None
    except json.JSONDecodeError:
        return None, "The PATCH answer was not JSON"


def show_stored(book_id, title, reading, stored):
    if reading.get("openingKnown"):
        location = stored.get("firstLineLocation")
        where = " (%s)" % location if location else ""
        first = "First line%s: %s" % (where, one_line(stored.get("incipit")))
        approvals = approval_text(stored.get("ecclesiasticalApprovals"))
    else:
        first = "First line: left unchanged"
        approvals = "left unchanged"
    if reading.get("endingKnown"):
        last = "Last line: %s" % one_line(stored.get("explicit"))
    else:
        last = "Last line: left unchanged"
    say("%s  %s — stored. %s. %s. Approvals: %s." % (book_id, title, first, last, approvals))


def main():
    client = Client()
    client.login()
    ids = matches(client)
    chosen = ids[SKIP:]
    if LIMIT is not None:
        chosen = chosen[:LIMIT]
    say("%s titles to process (%s matched, skipped %s)." % (len(chosen), len(ids), SKIP))
    if not chosen:
        return 0
    stored_count = 0
    failed = 0
    for book_id in chosen:
        title = title_of(client, book_id)
        say("%s  %s" % (book_id, title))
        reading, error = run_job(client, book_id)
        if error:
            say("%s  %s — error: %s" % (book_id, title, one_line(error)))
            failed += 1
            continue
        if not reading.get("success"):
            message = reading.get("errorMessage") or "The reading did not succeed"
            say("%s  %s — error: %s" % (book_id, title, one_line(message)))
            failed += 1
            continue
        if not reading.get("openingKnown") and not reading.get("endingKnown"):
            say("%s  %s — error: The model answer was not usable" % (book_id, title))
            failed += 1
            continue
        saved, error = store(client, book_id, reading)
        if error:
            say("%s  %s — error: %s" % (book_id, title, one_line(error)))
            failed += 1
            continue
        show_stored(book_id, saved.get("title") or title, reading, saved)
        stored_count += 1
    say("Done. %s stored, %s failed." % (stored_count, failed))
    return 0


if __name__ == "__main__":
    sys.exit(main())
PY

#!/bin/bash
# Deploy or redeploy the library production clone on the OCI VM from `main`.
# Run on the VM:  cd /opt/apps/library && ./oci/deploy-oci.sh
# The weekly cron (oci-work: vm/weekly-redeploy.sh) wraps this with tagging, a health check
# and rollback. Postgres is the shared container (volume library_library-pg) and is not rebuilt here.
set -euo pipefail
cd "$(dirname "$0")/.."
BRANCH=${BRANCH:-main}
if [ "${NO_PULL:-0}" != 1 ]; then
  git fetch -q origin "$BRANCH" && git checkout -q -B "$BRANCH" FETCH_HEAD
fi
if [ ! -f oci/.env ]; then
  echo "Missing oci/.env: copy oci/env.example and fill in the local Postgres password." >&2
  exit 1
fi
docker compose -f oci/docker-compose.yml --env-file oci/.env up -d --build
docker compose -f oci/docker-compose.yml --env-file oci/.env ps

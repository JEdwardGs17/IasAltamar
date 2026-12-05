#!/usr/bin/env bash
# Loads the 400,000 synthetic transfers into the database started by docker compose.
# The API must have started once before, so Flyway has created the schema and the seed data.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/../.." && pwd)"

docker compose -f "$ROOT_DIR/docker-compose.yml" exec -T postgres \
    psql -v ON_ERROR_STOP=1 -U altamar -d altamar < "$ROOT_DIR/IasAltamarBack/scripts/generate-volume.sql"

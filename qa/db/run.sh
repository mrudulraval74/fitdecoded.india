#!/usr/bin/env bash
# Applies every migration to a throwaway local Postgres and runs the access and privacy checks.
# Needs PostgreSQL 15+ binaries (apt install postgresql). Usage: qa/db/run.sh
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
BIN="$(ls -d /usr/lib/postgresql/*/bin | sort -V | tail -1)"
DIR="$(mktemp -d)"; PORT=55432
if [ "$(id -u)" = 0 ]; then chown postgres "$DIR"; AS=(su postgres -c); else AS=(bash -c); fi
trap '"${AS[@]}" "$BIN/pg_ctl -D $DIR/data stop -m fast" >/dev/null 2>&1 || true; rm -rf "$DIR"' EXIT
# Unix socket only (no TCP port), so it can't clash with another Postgres.
"${AS[@]}" "'$BIN/initdb' -D '$DIR/data' -A trust >/dev/null && '$BIN/pg_ctl' -D '$DIR/data' -o \"-p $PORT -k $DIR -c listen_addresses=''\" -l '$DIR/log' start >/dev/null"
PSQL=(psql -h "$DIR" -p "$PORT" -U postgres -d postgres -q -v ON_ERROR_STOP=1)
"${PSQL[@]}" -f "$ROOT/qa/db/supabase_stubs.sql"
for f in "$ROOT"/supabase/migrations/*.sql; do echo "apply $(basename "$f")"; "${PSQL[@]}" -f "$f" 2>&1 | grep -v NOTICE || true; done
# Self-service account deletion lives in the setup script, not a migration.
sed -n '/create or replace function public.delete_user/,$p' "$ROOT/docs/SUPABASE_SETUP.sql" | "${PSQL[@]}"
"${PSQL[@]}" -f "$ROOT/qa/db/access_test.sql" 2>&1 | sed -n 's/.*NOTICE:  //p; /ERROR/p'
echo "All database checks passed."

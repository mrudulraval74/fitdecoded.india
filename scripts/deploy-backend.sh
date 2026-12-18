#!/usr/bin/env bash
# Deploys the redesign's backend changes to Supabase in one go.
# Run from the repo root after `npx supabase login` and `npx supabase link --project-ref <ref>`.
#
# The project's migration history has entries from another app, so `supabase db push` refuses to run
# (see docs/OWNER_CONSOLE.md). The migration is applied with `db query --remote -f` instead.
set -euo pipefail
cd "$(dirname "$0")/.."

MIGRATION=supabase/migrations/20261216000000_feature_usage_and_request_logs.sql

echo "1/2  Applying $MIGRATION"
npx supabase db query --remote -f "$MIGRATION"

echo "2/2  Deploying edge functions"
# These three are called by the app or by Google with no user JWT; each checks its own input.
for f in app-sync ai-proxy billing-webhook-google-rtdn; do
  npx supabase functions deploy "$f" --no-verify-jwt
done
# Owner-only functions keep the JWT check.
for f in owner-plans owner-refund; do
  npx supabase functions deploy "$f"
done

echo "Done. Check the owner console: App › Server logs should show requests within a minute."

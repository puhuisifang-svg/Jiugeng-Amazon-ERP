#!/usr/bin/env bash
# Called by trusted workflows before build/merge; no activation capability invoked.
set -euo pipefail
umask 077
[[ $# -ge 1 && $1 =~ ^[0-9a-f]{40}$ ]] || exit 2
revision=$1
shift
folder=$(mktemp -d "${RUNNER_TEMP:-/tmp}/erp-preflight.XXXXXX")
trap 'rm -f "$folder/key" "$folder/known_hosts"; rmdir "$folder"' EXIT
printf '%s\n' "$DEPLOY_KEY" > "$folder/key"
printf '%s\n' "$KNOWN_HOSTS" > "$folder/known_hosts"
export DEPLOY_KEY_FILE="$folder/key" DEPLOY_KNOWN_HOSTS_FILE="$folder/known_hosts"
python3 scripts/production/release_control.py preflight "$revision" --report release-reports/preflight.json "$@"

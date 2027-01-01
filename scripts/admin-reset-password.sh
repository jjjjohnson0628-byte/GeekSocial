#!/bin/bash
# Owner-only password reset. Requires ADMIN_API_KEY in the environment.
# The key is never printed.
set -euo pipefail

SERVER="${SOCIAL_APP_SERVER:-https://geeksocial.onrender.com}"
USERNAME=""
PASSWORD=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    --username) USERNAME="$2"; shift 2 ;;
    --password) PASSWORD="$2"; shift 2 ;;
    --server) SERVER="$2"; shift 2 ;;
    *) echo "Usage: ADMIN_API_KEY=... $0 --username NAME --password NEWPASS [--server URL]"; exit 1 ;;
  esac
done

if [[ -z "${ADMIN_API_KEY:-}" ]]; then
  echo "ADMIN_API_KEY is not set"
  exit 1
fi
if [[ -z "$USERNAME" || -z "$PASSWORD" ]]; then
  echo "Usage: ADMIN_API_KEY=... $0 --username NAME --password NEWPASS [--server URL]"
  exit 1
fi

python3 - "$SERVER" "$USERNAME" "$PASSWORD" <<'PY'
import json, os, sys, urllib.request, urllib.error
server, username, password = sys.argv[1], sys.argv[2], sys.argv[3]
url = server.rstrip("/") + "/api/admin/reset-password"
body = json.dumps({"username": username, "newPassword": password}).encode()
req = urllib.request.Request(url, data=body, method="POST")
req.add_header("Content-Type", "application/json")
req.add_header("X-Admin-Key", os.environ["ADMIN_API_KEY"])
try:
    with urllib.request.urlopen(req, timeout=60) as resp:
        print(resp.read().decode())
except urllib.error.HTTPError as e:
    print(e.read().decode(), file=sys.stderr)
    sys.exit(1)
PY

#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"

if ! command -v java >/dev/null 2>&1; then
    echo "ERROR: Java is not installed or not in PATH"
    exit 1
fi

echo "Compiling SocialAppServer..."
bash scripts/build-server.sh
echo "Starting server on http://127.0.0.1:${PORT:-8080} ..."
java -cp "out/server:lib/gson-2.10.1.jar:lib/postgresql-42.7.7.jar" SocialAppServer

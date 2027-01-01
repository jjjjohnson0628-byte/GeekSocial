#!/bin/bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
bash scripts/build-server.sh
java -cp "out/server:lib/gson-2.10.1.jar:lib/postgresql-42.7.7.jar" SocialAppServer

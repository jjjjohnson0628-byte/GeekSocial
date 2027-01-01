#!/bin/bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
mkdir -p out/server
javac -cp "lib/gson-2.10.1.jar:lib/postgresql-42.7.7.jar" -d out/server \
  PasswordHasher.java Validation.java Models.java DataStore.java \
  FileDataStore.java PostgresDataStore.java DataStores.java SocialAppServer.java
echo "Server build complete: out/server"

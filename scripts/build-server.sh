#!/bin/bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
mkdir -p out/server
javac -cp "lib/gson-2.10.1.jar:lib/bson-5.17.0.jar:lib/mongodb-driver-core-5.17.0.jar:lib/mongodb-driver-sync-5.17.0.jar:lib/slf4j-api-2.0.5.jar" -d out/server \
  PasswordHasher.java Validation.java PolicyVersions.java Models.java DataStore.java \
  FileDataStore.java MongoDataStore.java DataStores.java SocialAppServer.java
echo "Server build complete: out/server"

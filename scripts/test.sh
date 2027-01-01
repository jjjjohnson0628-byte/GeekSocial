#!/bin/bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
mkdir -p out/tests
javac -d out/tests PasswordHasher.java tests/PasswordHasherTest.java
java -cp out/tests PasswordHasherTest
python3 tests/run-api-tests.py

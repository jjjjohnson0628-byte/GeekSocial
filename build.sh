#!/bin/bash
# Build script for SocialApp (macOS/Linux)
set -euo pipefail
cd "$(dirname "$0")"
bash scripts/build-desktop.sh
jar cfm GeekSocial.jar manifest.txt -C out/desktop .
echo "Build complete!"

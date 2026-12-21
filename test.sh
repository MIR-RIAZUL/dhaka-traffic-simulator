#!/usr/bin/env bash
# Portable test runner (Linux/macOS).
set -euo pipefail
cd "$(dirname "$0")"
if [ -x ./mvnw ]; then exec ./mvnw test; fi
if command -v mvn >/dev/null 2>&1; then exec mvn test; fi
echo "ERROR: Maven not found. Install JDK 17+ and Maven 3.9+, or add mvn to PATH." >&2
exit 1

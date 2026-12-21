#!/usr/bin/env bash
# Portable launcher (Linux/macOS): Maven Wrapper if present, else mvn on PATH.
set -euo pipefail
cd "$(dirname "$0")"
if [ -x ./mvnw ]; then exec ./mvnw spring-boot:run; fi
if command -v mvn >/dev/null 2>&1; then exec mvn spring-boot:run; fi
echo "ERROR: Maven not found. Install JDK 17+ and Maven 3.9+, or add mvn to PATH." >&2
exit 1

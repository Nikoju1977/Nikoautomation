#!/usr/bin/env bash
set -euo pipefail
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac --release 8 -d "$out" app/src/main/java/fr/studioniko/automation/ModelCatalog.java tests/java/ModelCatalogTest.java
java -cp "$out" fr.studioniko.automation.ModelCatalogTest

#!/usr/bin/env bash
set -euo pipefail
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac --release 8 -d "$out" app/src/main/java/fr/studioniko/automation/ModelCatalog.java tests/java/ModelCatalogTest.java app/src/main/java/fr/studioniko/automation/BundledModel.java tests/java/BundledModelTest.java
java -cp "$out" fr.studioniko.automation.ModelCatalogTest
java -cp "$out" fr.studioniko.automation.BundledModelTest

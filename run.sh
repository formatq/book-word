#!/usr/bin/env bash
set -e
cd "$(dirname "$0")"
echo "Building..."
mvn -q package -DskipTests
echo "Running..."
java -jar target/vocabulary-1.0.0-SNAPSHOT.jar

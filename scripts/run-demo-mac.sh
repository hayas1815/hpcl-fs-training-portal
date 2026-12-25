#!/bin/zsh
set -e
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
JAR="$ROOT/backend/target/fs-training-portal.jar"
if [ ! -f "$JAR" ]; then
  cd "$ROOT/frontend" && npm ci && npm run build
  rm -rf "$ROOT/backend/src/main/resources/static"
  mkdir -p "$ROOT/backend/src/main/resources/static"
  cp -R "$ROOT/frontend/dist/." "$ROOT/backend/src/main/resources/static/"
  cd "$ROOT/backend"
  mvn -q -DskipTests package
fi
cd "$ROOT/backend"
java -jar target/fs-training-portal.jar --spring.profiles.active=demo --server.address=0.0.0.0 --server.port=${SERVER_PORT:-8080}

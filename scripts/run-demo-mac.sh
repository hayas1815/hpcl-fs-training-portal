#!/bin/zsh
set -e
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

# Always rebuild from current source unless SKIP_BUILD=1 is set.
if [ "${SKIP_BUILD:-0}" != "1" ]; then
  echo "Building frontend..."
  cd "$ROOT/frontend"
  if [ ! -d node_modules ]; then
    npm ci
  fi
  npm run build
  rm -rf "$ROOT/backend/src/main/resources/static"
  mkdir -p "$ROOT/backend/src/main/resources/static"
  cp -R "$ROOT/frontend/dist/." "$ROOT/backend/src/main/resources/static/"
  echo "Building backend jar..."
  cd "$ROOT/backend"
  ./mvnw -q -DskipTests package
fi

cd "$ROOT/backend"
java -jar target/fs-training-portal.jar --spring.profiles.active=demo --server.address=0.0.0.0 --server.port=${SERVER_PORT:-8080}

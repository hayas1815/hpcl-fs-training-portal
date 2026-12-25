@echo off
setlocal
cd /d "%~dp0\..\backend"
if not defined SERVER_PORT set SERVER_PORT=8080
if not defined DB_URL set DB_URL=jdbc:oracle:thin:@//SERVER:1521/SERVICE
if not defined DB_USERNAME set DB_USERNAME=FS_TRAINING
if not defined DB_PASSWORD (
  echo Set DB_PASSWORD before starting.
  echo Example: set DB_PASSWORD=YOUR_PASSWORD
  exit /b 1
)
set SPRING_PROFILES_ACTIVE=oracle
set SEED_DEMO=false
set SERVER_ADDRESS=0.0.0.0
java -jar target\fs-training-portal.jar --server.address=0.0.0.0 --server.port=%SERVER_PORT%

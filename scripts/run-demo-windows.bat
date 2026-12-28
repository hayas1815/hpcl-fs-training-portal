@echo off
setlocal
cd /d "%~dp0\.."
if not "%SKIP_BUILD%"=="1" (
  echo Building frontend...
  cd frontend
  if not exist node_modules call npm ci
  call npm run build
  cd ..
  if exist backend\src\main\resources\static rmdir /s /q backend\src\main\resources\static
  mkdir backend\src\main\resources\static
  xcopy /E /I /Y frontend\dist\* backend\src\main\resources\static\*
  echo Building backend jar...
  cd backend
  call mvnw.cmd -q -DskipTests package
  cd ..
)
cd backend
if "%SERVER_PORT%"=="" set SERVER_PORT=8080
java -jar target\fs-training-portal.jar --spring.profiles.active=demo --server.address=0.0.0.0 --server.port=%SERVER_PORT%

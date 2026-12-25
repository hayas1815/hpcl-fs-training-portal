@echo off
setlocal
cd /d "%~dp0\.."
if not exist "backend\target\fs-training-portal.jar" (
  cd frontend
  call npm ci
  call npm run build
  cd ..
  if exist backend\src\main\resources\static rmdir /s /q backend\src\main\resources\static
  mkdir backend\src\main\resources\static
  xcopy /E /I /Y frontend\dist\* backend\src\main\resources\static\*
  cd backend
  call mvnw.cmd -q -DskipTests package
  cd ..
)
cd backend
if "%SERVER_PORT%"=="" set SERVER_PORT=8080
java -jar target\fs-training-portal.jar --spring.profiles.active=demo --server.address=0.0.0.0 --server.port=%SERVER_PORT%

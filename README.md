# HPCL Fire & Safety Training Management Portal

A complete internship project for managing Fire & Safety training sessions, attendance, participant assessments, feedback and statutory reports.

- Frontend: React 18 + Vite
- Backend: Java 17 / Spring Boot 3.5.16
- Demo database: H2 file database in Oracle compatibility mode
- Production target: Oracle Database
- Authentication: JWT + BCrypt
- Reports: JSON preview, Excel (.xlsx), PDF

> The demo uses synthetic data only. It must not be presented as real employee/official HPCL operational data.

## Project structure

```text
frontend/src/                 React UI, forms and participant flow
backend/src/main/java/        Spring Boot API and database entities
backend/src/main/resources/   Application configuration and packaged frontend
database/oracle-schema.sql    Oracle table definition baseline
scripts/                      Mac, Windows demo and Oracle run scripts
docs/                        Screenshots and final reports
```

## Quick demo run on Mac

Prerequisites: Java 17+, Node 22+ (Maven wrapper is included; no separate Maven install needed).

The script rebuilds the frontend and backend jar on every start, so it always runs the latest source code. To skip rebuilding when only restarting, use `SKIP_BUILD=1 ./scripts/run-demo-mac.sh`.

```bash
cd /Users/dewanshsingh/Documents/intenship_haya
chmod +x scripts/run-demo-mac.sh
./scripts/run-demo-mac.sh
```

If the browser still shows an older version after rebuilding, stop every old server first (`pkill -f "fs-training-portal.jar"`), confirm port 8080 is free, restart the script, then hard-refresh the browser (`Cmd+Shift+R`).

Open:

```text
http://localhost:8080
```

Officer login:

```text
Username: fs.officer
Password: Fs@12345
```

Participant demo:

```text
http://localhost:8080/participant/wpr-live-demo
```

Stop the server:

```bash
pkill -f "fs-training-portal.jar"
```

Reset the demo database:

```bash
rm -rf backend/data
./scripts/run-demo-mac.sh
```

## Development mode

Terminal 1:

```bash
cd frontend
npm ci
npm run dev
```

Terminal 2:

```bash
cd backend
mvn spring-boot:run
```

Frontend development server: `http://localhost:5173`  
Backend API: `http://localhost:8080/api`

## Run on the HPCL office network

Before deployment, obtain these details from the Oracle DBA/mentor:

- Oracle host and port
- Oracle service name or SID
- Oracle application user and password
- Approved server-PC IP/hostname
- Whether an application server port or reverse proxy is approved
- Whether Windows firewall rules require change
- Whether HTTPS/certificate termination is required

The application server listens on every network interface when `server.address=0.0.0.0` is used.

### 1. Prepare Oracle

Ask the DBA to create a dedicated Oracle schema user, for example:

```sql
CREATE USER FS_TRAINING IDENTIFIED BY "UseAStrongGeneratedPassword";
ALTER USER FS_TRAINING QUOTA UNLIMITED ON USERS;
GRANT CREATE SESSION, CREATE TABLE, CREATE VIEW, CREATE SEQUENCE,
      CREATE INDEX, CREATE PROCEDURE, CREATE TRIGGER TO FS_TRAINING;
```

Run `database/oracle-schema.sql` while connected as `FS_TRAINING`.

Do not use the demo password or the default password from source code in a real deployment.

### 2. Build

On the Windows PC:

```bat
cd C:\path\to\hpcl-fs-training-portal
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
```

Java 17 or later is required. Java 17 is the supported build target.

### 3. Configure environment variables

Open Command Prompt or PowerShell and set:

```bat
set DB_URL=jdbc:oracle:thin:@//ORACLE_HOST:1521/ORACLE_SERVICE
set DB_USERNAME=FS_TRAINING
set DB_PASSWORD=YOUR_ORACLE_PASSWORD
set SPRING_PROFILES_ACTIVE=oracle
set SEED_DEMO=false
set APP_JWT_SECRET=replace-with-a-random-secret-of-at-least-32-characters
set APP_OFFICER_USERNAME=fs.officer
set APP_OFFICER_PASSWORD=replace-with-a-production-password
set APP_OFFICER_NAME=F&S Nodal Officer
set APP_OFFICER_EMAIL=fs.officer@hpcl.in
set APP_UI_BASE_URL=http://SERVER_IP:8080
set APP_PASSWORD_RESET_EXPIRY_MINUTES=30
set SERVER_PORT=8080
set APP_CORS_ORIGINS=http://SERVER_IP:8080
```

`APP_CORS_ORIGINS` accepts comma-separated origins and patterns, for example `https://*.trycloudflare.com` or `*` for a Cloudflare quick tunnel / LAN phone access. The launcher script sets it to `*`.

Optional email/SMTP settings for password-reset emails (when these are disabled or delivery fails, the forgot-password screen shows a one-time demo reset link instead):

```bat
set APP_MAIL_ENABLED=true
set APP_MAIL_FROM=no-reply@hpcl.in
set APP_SMTP_HOST=smtp.example.hpcl.in
set APP_SMTP_PORT=587
set APP_SMTP_USERNAME=your-smtp-username
set APP_SMTP_PASSWORD=your-smtp-password
set APP_SMTP_STARTTLS=true
set APP_SMTP_SSL=false
```

The officer's registered email (`APP_OFFICER_EMAIL`) must match the mailbox that should receive reset links. The reset link is built from `APP_UI_BASE_URL` (for example `http://SERVER_IP:8080/reset-password?token=...`).

For persistent Windows environment variables:

```bat
setx DB_URL "jdbc:oracle:thin:@//ORACLE_HOST:1521/ORACLE_SERVICE"
setx DB_USERNAME "FS_TRAINING"
setx DB_PASSWORD "YOUR_ORACLE_PASSWORD"
setx SPRING_PROFILES_ACTIVE "oracle"
setx SEED_DEMO "false"
setx APP_JWT_SECRET "replace-with-a-random-secret-of-at-least-32-characters"
```

Do not commit passwords or secrets to GitHub.

### 4. Allow the office network

Run `scripts/allow-office-port-firewall.ps1` as Administrator.

Or manually allow inbound TCP port `8080` in Windows Defender Firewall.

Find the server-PC IPv4 address:

```bat
ipconfig
```

Open on another office PC:

```text
http://SERVER_IP:8080
```

Example:

```text
http://10.25.40.12:8080
```

For HTTPS, place IIS/nginx/Apache or the approved intranet reverse proxy in front of port 8080. Do not expose the Java port directly to the internet.

### 5. Start the Oracle application

```bat
cd C:\path\to\hpcl-fs-training-portal
scripts\run-oracle-windows.bat
```

Or directly:

```bat
cd backend
java -jar target\fs-training-portal.jar --spring.profiles.active=oracle --server.address=0.0.0.0 --server.port=8080
```

Verify:

```text
http://SERVER_IP:8080/login
```

## Oracle migration checks

1. Run `database/oracle-schema.sql` as `FS_TRAINING`.
2. Set `SEED_DEMO=false`.
3. Start the app once.
4. Log in with the production officer account configured by environment variables.
5. Import the real employee master CSV.
6. Verify employee departments match the recurring-programme department names exactly.
7. Create or import training types and question banks.
8. Create a test session using non-real/sanitised data.
9. Test participant verification, 10-question assessment, pass/fail and feedback.
10. Test all six reports, Excel and PDF exports.
11. Test the Audit section (recorded actions, filters and undo/recovery) and the forgot/reset password flow.
12. Ask the DBA to inspect Oracle tables and application logs.
13. Configure backup and restore for the Oracle schema.

For recurring compliance names, the seed/type names must match the source requirements exactly:

- Safety & Emergency Preparedness Training
- Work Permit Refresher Training
- ISO 45001 Internal Auditor Training
- Refresher Training for F&S Employees

## Project reports and deployment notes

The HPCL internship project report is available as:

- `docs/reports/Project_Report.docx`
- `docs/reports/Project_Report.pdf`

## Demo video

A short narrated walkthrough of the portal (login, dashboard pending-list drawer, training sessions, participant assessment, question bank, master data, reports and audit trail) is available at:

- `docs/demo/HPCL_FS_Training_Portal_Demo.mp4`

VS Code, office-PC and hosting guidance is in:

- `docs/reports/VSCode_Office_and_Deployment_Notes.md`

## Employee CSV format

```csv
empNo,name,grade,designation,department,section,gender,email,roName,roEmail
90000109,Rajesh Naidu,E6,Senior Manager (Operations),Operations,CDU/VDU,Male,rajesh@example.com,Vikram Bhat,vikram@example.com
```

The employee number must be exactly 8 digits.

## Question CSV format

```csv
question,optionA,optionB,optionC,optionD,correctOption
What is the first step when a fire is detected?,Raise the alarm,Ignore it,Finish the task,Wait for a call,A
```

## Portal features

- **Employee-number searches:** every employee search box in the portal (trainers, attendance, employees, reports) accepts an employee number of at most 8 digits. Name searches are still supported.
- **Add a whole department to a session:** while creating or editing a session, or adding attendees from the session page, select a department and click **Add all employees of department**. Every active employee of that department is added to the attendance list; existing attendees, trainers and inactive records are skipped automatically.
- **Forgot password (prepared for email/SMTP):** the officer login page has a **Forgot password?** link. A single-use reset token is generated for the F&S Officer account and, when mail is configured, emailed to the registered address. While email delivery is disabled, the screen shows a demo reset link so the password can be changed immediately. Tokens expire after `APP_PASSWORD_RESET_EXPIRY_MINUTES` (default 30 minutes) and only their SHA-256 hash is stored.
- **Share session information separately:** every training session has **Share with trainers** (editable schedule, venue, trainer, participant-count and assessment message with Copy, WhatsApp and Gmail actions) and **Share with employees** (employee message plus the participant link, QR code, Copy, WhatsApp and Gmail BCC actions).
- **Audit & recovery:** every important action (logins, password changes, session create/update/delete, attendance changes, assessment resets, employee and question master changes, imports) is recorded in the **Audit** section with actor, time and details. Actions that can be safely reversed store a recovery snapshot so they can be undone (for example a deleted session or removed attendee can be restored). Undo actions are themselves recorded.

## Important operating rules

- A participant must be on the session attendance list.
- The participant receives 10 random questions from the active question bank.
- One assessment attempt is allowed unless reset by an officer.
- 7 or more correct answers mark attendance PRESENT; below 7 marks ABSENT.
- Feedback is accepted once after employee verification.
- Only PRESENT attendance is counted for training history and recurring compliance.
- Pending compliance is calculated against the recurring validity period and as-on date.

## Testing

```bash
cd backend
mvn -q test
```

The integration tests use an isolated in-memory H2 database and do not modify the demo/Oracle database.

## Security notes

- JWT authentication is used for officer APIs.
- Participant routes are public and use an opaque session token.
- Passwords are stored as BCrypt hashes.
- Change the JWT secret and officer password before office deployment.
- Keep database credentials outside source control.
- Restrict the office server to the approved intranet network.
- Use HTTPS and an approved certificate for real production use.

## Team

- Hayagreevan K: Backend and database
- Karthika I: React frontend, UX and participant flow
- Keerthanadevi M: Testing, reports and documentation


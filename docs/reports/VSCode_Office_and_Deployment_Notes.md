# VS Code on the Office PC

VS Code is suitable for continuing development on the office Windows PC. It can edit Java, React, SQL and documentation and use GitHub Copilot or other approved AI coding tools.

Before using VS Code:
- confirm the office IT policy allows the AI extension and external model access;
- do not paste Oracle passwords, JWT secrets or employee personal data into prompts;
- use synthetic data for debugging;
- commit only through the approved GitHub account;
- keep database credentials in environment variables;
- ask the Oracle DBA before running schema changes.

## Development steps

1. Clone the repository.
2. Open the project root in VS Code.
3. Install Java, Maven and Node 22/24.
4. Install the Java and React/TypeScript extensions only if approved.
5. Run demo mode locally.
6. Test Oracle connectivity in a disposable test schema.
7. Commit and push only after review.

# Deployment availability

The application is deployable to an office server or approved company hosting platform.

## Vercel and public cloud

Vercel is not the recommended primary deployment target for this application because it uses Spring Boot, Oracle JDBC, server-side file/database operations and a single persistent Java process. It could be used only as a frontend host with a separately deployed Spring Boot backend, subject to Oracle network security approval.

## Recommended deployment targets

1. HPCL approved Windows/Linux application server — recommended.
2. Company private container platform — recommended only if Oracle network access and persistent restart policy are approved.
3. Internal IIS/nginx/Apache reverse proxy in front of Spring Boot — recommended.
4. Vercel/Netlify frontend plus a company-hosted Java backend — possible, but not preferred.
5. Public Oracle Cloud/AWS/Azure — only if HPCL security policy permits and data residency is approved.

## Production deployment blockers to confirm

- Oracle host, port and service name
- Oracle production credentials
- SMTP/MS Exchange settings
- Production officer password
- JWT secret
- HTTPS certificate and DNS name
- Office firewall and allowed IP ranges
- Approved server PC or application server
- Backup and restore owner
- Monitoring and restart procedure
- Employee/SSO identity source

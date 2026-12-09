# Security Policy

## Reporting a vulnerability

If you find a security issue, please email the maintainer instead of opening a
public issue. Include reproduction steps and the affected version/commit.

## Secrets in this repository

This repository intentionally contains **no provider API keys, database
passwords, TLS private keys or production host credentials**.

- Provider keys are entered at runtime in the admin console and encrypted with
  `AES_KEY` before being stored in MySQL.
- Demo secrets in `.env.example` and `application.yml` are placeholders. They
  must be replaced before any non-local deployment.
- The seeded admin account (`admin` / `admin123`) is for local evaluation only;
  change the password immediately after first login.

## Hardening checklist for self-hosting

1. Replace `JWT_SECRET`, `AES_KEY`, `FILE_SIGNING_SECRET`, `DB_PASSWORD`.
2. Run with `SPRING_PROFILES_ACTIVE=prod` to disable Swagger and detailed
   actuator endpoints.
3. Put the app behind HTTPS and restrict `CORS_ALLOWED_ORIGINS`.
4. Rotate provider keys on a schedule and revoke unused keys.
5. Keep `.env` and certificate files outside version control.

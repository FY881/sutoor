# Security policy · سياسة الأمان

## Reporting a vulnerability
Please **do not open a public issue**. Report privately through GitHub's
[private vulnerability reporting](../../security/advisories/new) for this repository, or contact the repository owner directly.
Include the affected component (reader `app.sutoor.reader`, owner app `app.sutoor.admin`, or the Cloudflare backend), steps to reproduce, and the version (`versionName`).

You will get an acknowledgement within a few days. Please give us reasonable time to fix the issue before any disclosure.

## Scope and design notes
- The reader works offline; the backend is fail-open, so reading never depends on it.
- The backend closes CORS, caps request bodies and rate-limits per IP and per install.
- Every owner/admin request is signed with an Ed25519 device key, needs a recent biometric re-auth for writes, and is written to an append-only, hash-chained audit log.
- AI agents in the owner app can only create drafts; the owner approves anything user-visible.
- Secrets (keystores, tokens, pairing codes, account ids) are never committed.

## Supported versions
| Version | Supported |
|---|---|
| 1.0.x (rc) | ✅ |
| < 1.0 | ❌ |

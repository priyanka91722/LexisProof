# LexisProof
AI-assisted evidence analysis. It assists a human reviewer and never decides guilt, authenticity or admissibility.
**Use synthetic files only. Do not upload real case files.**

Status: Phase 1 backend (auth, cases, upload, hash check, audit log). Frontend and analysis features are not built yet.

Environment variables: `DB_URL` (jdbc:postgresql://...), `DB_USER`, `DB_PASSWORD`, `JWT_SECRET` (32+ characters), `CORS_ORIGIN`, `S3_ENDPOINT`, `S3_REGION`, `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`.
Tests: `cd backend && mvn verify` (needs Docker).

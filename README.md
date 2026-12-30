# LexisProof
AI-assisted evidence analysis. It assists a human reviewer and never decides guilt, authenticity or admissibility.
**Use synthetic files only. Do not upload real case files.**

Status: Phase 1 (auth, cases, upload, download, hash check, audit log, web UI). Analysis features are not built yet.

Frontend: `cd frontend && npm ci && npm run dev`. Set `VITE_API_URL` to the backend address.

Environment variables: `DB_URL` (jdbc:postgresql://...), `DB_USER`, `DB_PASSWORD`, `JWT_SECRET` (32+ characters), `CORS_ORIGIN`, `S3_ENDPOINT`, `S3_REGION`, `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`.
Tests: `cd backend && mvn verify` (needs Docker).

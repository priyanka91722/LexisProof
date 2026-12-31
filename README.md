# LexisProof

AI-assisted evidence analysis. It helps a person review evidence and never decides guilt, authenticity or admissibility.
**Use synthetic files only. Do not upload real case files.**

API: https://lexisproof-api.onrender.com (free hosting, so the first request can take a while).

## Problem
Checking statements, documents, images and audio by hand is slow, and contradictions get missed.

## Features
Roles and private cases; upload with content checks; text extraction and OCR; facts linked to source passages; editable transcripts; image indicators; contradiction review; timeline; search; PDF report; SHA-256 and append-only audit log.

## Architecture
```mermaid
flowchart LR
  UI[React on Vercel] --> API[Spring Boot on Render]
  API --> DB[(Neon Postgres)]
  API --> S3[(Supabase Storage)]
  API --> G[Gemini]
  API --> W[Groq Whisper]
```
Stack: Java 21, Spring Boot, Spring Security, JPA, Spring AI, Flyway, Tika, PDFBox, Tess4J, React, TypeScript, Tailwind.

## Local setup
The app is configured through the environment variables below. With them in `.env`, run `docker build -t lexisproof ./backend` and `docker run --env-file .env -p 8080:8080 lexisproof`.
Frontend: `cd frontend && npm ci && npm run dev`.

| Variable | Value |
|---|---|
| DB_URL | `jdbc:postgresql://HOST/DB?sslmode=require` |
| DB_USER, DB_PASSWORD | database login |
| JWT_SECRET | random, 32+ characters |
| CORS_ORIGIN | frontend address, no trailing slash |
| S3_ENDPOINT, S3_REGION, S3_BUCKET, S3_ACCESS_KEY, S3_SECRET_KEY | S3-compatible storage |
| GEMINI_API_KEY, GROQ_API_KEY, LLM_MODEL (optional) | AI services |
| VITE_API_URL (frontend) | backend address |

## API (under /api)
- Auth: `POST /auth/register`, `/auth/login`; `GET /auth/me`, `/health`
- Admin: `GET /admin/users`, `PATCH /admin/users/{id}`
- Cases: `GET|POST /cases`, `GET|PATCH /cases/{id}`, `POST /cases/{id}/archive`, `POST|DELETE /cases/{id}/members`
- Evidence: `GET|POST /cases/{id}/evidence`, `PATCH /evidence/{id}`, `GET /evidence/{id}/file|segments|image-check|ela`, `POST /evidence/{id}/verify`, `PATCH /segments/{id}`
- Analysis: `GET /cases/{id}/jobs|facts|contradictions|timeline|search?q=|report`, `POST /cases/{id}/analyze`, `POST /jobs/{id}/retry`, `PATCH /contradictions/{id}`

## Tests
`cd backend && mvn verify` (needs Java 21 and Docker). AI services are replaced by test stand-ins.

## Deployment
The React app is hosted on Vercel and the Spring Boot API (Docker) on Render, in Singapore. Data is in Neon Postgres and uploaded files are in a private Supabase Storage bucket. `render.yaml` describes the API service.

## Sample case
See [sample-case](sample-case/README.md).

## Limitations
- Free hosting sleeps when idle; the first request is slow and memory is small.
- No login rate limiting. No in-app admin screen.
- Scanned PDFs: 10 pages. Uploads: 20 MB.
- PDF report shows non-Latin characters as `?`.
- Timeline sorts by date, not time of day.
- Image checks are indicators only and can be wrong either way.

# AI Resume &amp; Job Description Matcher

Upload a resume PDF, paste a job description, and get an **explainable** match report:
a score you can check by hand, the skills you have and the ones you do not, honest
recommendations, and interview questions drawn from the job itself.

Built with Java 17, Spring Boot 3, Spring AI, MySQL, and React. The AI provider is
pluggable — it ships against Google Gemini's free tier and switches to OpenAI with a
single profile flag, no code changes.

---

## Table of contents

- [Problem](#problem)
- [Solution](#solution)
- [Features](#features)
- [Architecture](#architecture)
- [AI concepts used](#ai-concepts-used)
- [How the score is calculated](#how-the-score-is-calculated)
- [Technology stack](#technology-stack)
- [API endpoints](#api-endpoints)
- [Database](#database)
- [Environment variables](#environment-variables)
- [How to run](#how-to-run)
- [Testing](#testing)
- [Screenshots](#screenshots)
- [Design decisions worth defending](#design-decisions-worth-defending)
- [Future improvements](#future-improvements)

---

## Problem

Applying for a job means guessing. You read a job description, look at your resume, and
try to judge whether they line up — with no idea which of your skills the employer
actually cares about, or which of theirs you are missing.

The tools that claim to help mostly do not. They either count keywords, which rewards
stuffing your resume with words rather than having the experience, or they hand the whole
document to an AI and ask it for a score. That second approach produces a number that
changes between runs, cannot be explained, and cannot be checked. Some go further and
advise adding skills the candidate does not have, which is advice to lie.

## Solution

This application splits the work between AI and ordinary code along the line each is
actually good at.

**AI reads.** A large language model turns unstructured prose into structured facts:
which skills a job requires, which it prefers, which skills a resume genuinely claims.
An embedding model turns both documents into vectors so they can be compared by meaning
rather than by shared vocabulary.

**Java decides.** Cosine similarity, skill normalisation and comparison, keyword
matching, and the weighted final score are all plain, deterministic Java. The same
resume and job always produce the same score, every number can be traced to its inputs,
and the arithmetic is returned in the API response so it can be verified.

The model is never asked "how good is this candidate". That is the point.

---

## Features

| # | Feature | What it does |
|---|---|---|
| 1 | **Resume PDF upload** | Extracts text with Apache PDFBox. Rejects non-PDFs, corrupt files, password-protected files, and scans with no text layer |
| 2 | **Job description analysis** | LLM extracts required skills, preferred skills, technologies, tools, testing skills, and keywords as typed JSON |
| 3 | **Resume skill extraction** | LLM extracts the skills the resume genuinely claims, then Java normalises them to canonical form |
| 4 | **Embeddings** | Resume and job description embedded in a single batched request |
| 5 | **Semantic similarity** | Cosine similarity in pure Java, rescaled to a meaningful 0–100 |
| 6 | **Explainable match score** | Weighted formula computed in Java, with the full arithmetic returned |
| 7 | **Matching / missing skills** | Matching skills, missing required, missing preferred, missing keywords |
| 8 | **AI recommendations** | 3–5 typed suggestions that never advise claiming an unearned skill |
| 9 | **AI interview questions** | 5 technical, 3 scenario, 2 HR, each with a difficulty rating |

---

## Architecture

```
                       React + Vite  (port 5173)
                              │
                              │  JSON over HTTP, /api proxied
                              ▼
                  Spring Boot REST API  (port 8080)
                              │
                     Controller layer
                     validation, HTTP concerns
                              │
                      Service layer
                     orchestration + all scoring
              ┌───────────────┼───────────────────┐
              ▼               ▼                   ▼
       PdfTextExtractor   ai package        MatchingServices
       (Apache PDFBox)        │             (pure Java)
              │        ┌──────┴──────┐      · cosine similarity
              │        ▼             ▼      · skill comparison
              │   LlmAnalysis    Embedding  · keyword matching
              │    Service        Service   · weighted score
              │        │             │             │
              │        ▼             ▼             │
              │     Gemini       Gemini            │
              │  flash-lite    embedding-001       │
              │   (swappable for OpenAI)           │
              └────────────────┬──────────────────-┘
                               ▼
                       Spring Data JPA
                               ▼
                            MySQL
```

### Responsibility split

| The LLM does | The embedding model does | Java does |
|---|---|---|
| Job description analysis | Resume vector | PDF text extraction |
| Resume skill extraction | Job description vector | Cosine similarity |
| Resume recommendations | | Skill normalisation |
| Interview question generation | | Skill and keyword comparison |
| | | The weighted final score |
| | | Validation, persistence, error handling |

### Package structure

```
com.example.aimatcher
├── ai/          LlmAnalysisService, EmbeddingService, PromptTemplates,
│                and the records the model output binds onto
├── config/      CorsConfig, OpenApiConfig, ScoringProperties
├── controller/  Resume, JobDescription, Match, Interview
├── dto/         request/ and response/ records — entities are never returned directly
├── entity/      Resume, JobDescription, MatchResult
├── exception/   GlobalExceptionHandler + domain exceptions
├── parser/      PdfTextExtractor
├── repository/  Three Spring Data JPA repositories
├── service/     ResumeService, JobDescriptionService, MatchService,
│                SimilarityService, SkillMatchingService, InterviewService
└── util/        SkillNormalizer
```

Constructor injection throughout, via Lombok's `@RequiredArgsConstructor`.

---

## AI concepts used

### NLP — Natural Language Processing

A resume and a job description are unstructured prose written by different people with
different vocabularies. Turning that into comparable structured data is the core NLP
problem this project solves. It appears at three levels: text extraction from PDF
(`PdfTextExtractor`), information extraction by the LLM, and lexical normalisation
(`SkillNormalizer`) that reconciles "RESTful APIs" with "REST API".

### Generative AI

Two features generate new text rather than analysing existing text: the resume
recommendations and the interview questions. Both are constrained generation — the model
is given the deterministic analysis as facts and told what it may and may not say.

### LLM — Large Language Model

`gemini-3.5-flash-lite` via Spring AI, accessed through the `LlmAnalysisService` interface. It
performs four distinct tasks: job analysis, resume skill extraction, recommendations, and
interview questions. Every model call sits behind that interface, so the rest of the
application is testable without AI, and swapping providers is a configuration change.

### Prompt engineering

All prompts live in one file, [`PromptTemplates.java`](backend/src/main/java/com/example/aimatcher/ai/PromptTemplates.java),
so the prompt engineering is reviewable rather than scattered. Three techniques are used:

- **Role priming** — "You are an experienced technical recruiter who reads job
  descriptions precisely."
- **Explicit negative constraints** — never invent a skill; return an empty list rather
  than padding a category; never assign a score. The scoring prohibition is what keeps
  grading in Java where it stays explainable.
- **Structured output** — Spring AI's `.entity(Class)` appends a JSON schema to the
  prompt and binds the reply directly onto a Java record. There is no hand-written JSON
  parsing anywhere in this project. A reply that cannot be bound raises an exception
  rather than silently producing empty data.

Temperature is set to 0.2 for consistency.

### Embeddings

`gemini-embedding-001` maps each document to a high-dimensional vector whose direction
encodes meaning. Both documents are embedded in **one batched request** — they must come
from the same model to be comparable, and batching halves the latency.

### Semantic similarity

Cosine similarity measures the angle between two vectors:

```
cos(a, b) = (a · b) / (|a| × |b|)
```

Magnitude divides out, so only direction matters — the right property for text, where
direction carries meaning and length mostly reflects document size. This is why
*"Developed backend services using Spring Boot"* registers as close to *"Experience
developing Java Spring REST services"* despite sharing almost no wording.

Implemented in [`SimilarityService`](backend/src/main/java/com/example/aimatcher/service/SimilarityService.java)
and tested against values worked out by hand: identical vectors → 1, perpendicular → 0,
opposite → −1, and `[1,2,3]·[4,5,6]` → 32 / (√14·√77) = 0.974631846.

### Skill extraction

Two stages, deliberately separated. The LLM reads prose and lists claimed skills — a task
requiring language understanding. `SkillNormalizer` then maps each to a canonical form
using an explicit alias table — a task requiring determinism. Roughly 70 alias groups
collapse `java`/`Core Java`/`Java 17` → **Java**, `k8s` → **Kubernetes**,
`Amazon Web Services` → **AWS**.

Only genuine synonyms are collapsed. `Spring` and `Spring Boot` stay distinct, as do
`Java`/`JavaScript`, `MySQL`/`PostgreSQL`, and `Docker`/`Kubernetes`. Crediting a
candidate with a skill they never claimed is the worst failure this tool could have.

### Explainable scoring

Every score is computed by Java from AI-extracted facts, and every response carries its
own working:

```json
"breakdown": {
  "rawCosineSimilarity": 0.8734,
  "cosineFloor": 0.6,
  "requiredSkillsMatched": 3,
  "requiredSkillsTotal": 4,
  "keywordsMatched": 2,
  "keywordsTotal": 3,
  "semanticWeight": 0.5,
  "skillWeight": 0.3,
  "keywordWeight": 0.2,
  "formula": "score 77.8 = (84.0 x 0.50) + (75.0 x 0.30) + (66.7 x 0.20)"
}
```

Nobody has to trust the number. They can check it.

---

## How the score is calculated

```
AI Job Match Score =  50% × semantic similarity
                    + 30% × required skill match
                    + 20% × keyword match
```

Worked example:

```
semantic similarity  84  ×  0.50  =  42.0
required skills      90  ×  0.30  =  27.0
keywords             70  ×  0.20  =  14.0
                                     ─────
AI Job Match Score                    83.0
```

Weights live in `application.properties` and are **validated at startup** — if they do
not sum to 1.0, the application refuses to start and names the offending values. A
silently wrong weighting would produce plausible-looking scores that are meaningless.

### Semantic score rescaling

Raw cosine similarity between any two pieces of English prose sits in a narrow band,
roughly 0.6–0.9. Reported directly, a nurse's resume against a Java job would show about
**72%**, which is technically the true cosine and completely useless.

`app.scoring.cosine-floor=0.60` maps [0.60, 1.0] onto [0, 100]:

| Raw cosine | Reported |
|---|---|
| 1.00 | 100% |
| 0.90 | 75% |
| 0.80 | 50% |
| 0.70 | 25% |
| ≤ 0.60 | 0% |

One documented constant, applied identically to every comparison, with the raw cosine
returned alongside the rescaled figure. Set `cosine-floor=0.0` to report raw cosine
instead — no code change required.

### What the score is not

This is an **AI Job Match Score**. It is **not an ATS score**. It makes no claim about
what any particular employer's applicant tracking system would do with your resume, and
it should not be read as a prediction of whether you will be shortlisted.

---

## Technology stack

**Backend** — Java 17 · Spring Boot 3.4.5 · Maven · Spring Web · Spring Data JPA ·
Spring AI 1.0.0 · Lombok · Bean Validation
**AI** — Google Gemini `gemini-3.5-flash-lite` (chat) and `gemini-embedding-001` (embeddings)
via Spring AI, using Gemini's OpenAI-compatible API. Swappable to OpenAI via the `openai` profile.
**PDF** — Apache PDFBox 3.0.3
**Database** — MySQL 8
**Frontend** — React 18 · Vite 6 · plain CSS
**Testing** — JUnit 5 · Mockito · AssertJ · H2 (in-memory, tests only)
**Docs** — Springdoc OpenAPI 2.8.6 (Swagger UI)

---

## API endpoints

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/resume/upload` | Upload a resume PDF, extract and store its text |
| `POST` | `/api/job/analyze` | Analyse a job description into structured skills and keywords |
| `POST` | `/api/match` | Calculate the AI Job Match Score |
| `POST` | `/api/match/recommendations` | Generate 3–5 typed resume recommendations |
| `POST` | `/api/interview/questions` | Generate interview questions |
| `GET` | `/api/match/{id}` | Retrieve the stored scores for a past match |

Interactive documentation: **`http://localhost:8080/swagger-ui.html`**

Every endpoint documents its success response and each error it can return (400, 404,
413, 502, 500).

### Example — `POST /api/match`

Request:

```json
{ "resumeId": 1, "jobDescriptionId": 1 }
```

Response (abridged):

```json
{
  "matchId": 1,
  "finalScore": 77.8,
  "semanticScore": 84.0,
  "skillScore": 75.0,
  "keywordScore": 66.7,
  "breakdown": { "...": "see Explainable scoring above" },
  "matchingSkills": ["Java", "Spring Boot", "SQL", "Selenium"],
  "missingRequiredSkills": ["Docker"],
  "missingPreferredSkills": ["AWS"],
  "matchingKeywords": ["REST API", "Agile"],
  "missingKeywords": ["Microservices"]
}
```

### Error format

Every failure returns the same shape. It never contains a stack trace, a SQL statement,
or any configuration value, so an API key can never surface in an error response.

```json
{
  "status": 400,
  "error": "Bad Request",
  "message": "The uploaded file is not a valid PDF. Please upload a real PDF document.",
  "details": [],
  "path": "/api/resume/upload",
  "timestamp": "2026-08-26T01:19:23.935"
}
```

| Status | When |
|---|---|
| 400 | Invalid PDF, empty upload, missing or too-short job description, malformed JSON |
| 404 | No such resume, job description, or match result |
| 413 | File larger than 5MB |
| 502 | AI provider unreachable, or returned a response that could not be parsed |
| 500 | Anything unforeseen — logged in full on the server, reported generically |

---

## Database

Three tables, created automatically by Hibernate (`ddl-auto=update`).

**`resume`** — `id`, `file_name`, `extracted_text`, `created_at`
**`job_description`** — `id`, `description`, `created_at`
**`match_result`** — `id`, `resume_id`, `job_description_id`, `semantic_score`,
`skill_score`, `keyword_score`, `final_score`, `created_at`

`resume_id` and `job_description_id` are plain columns rather than JPA associations,
which keeps serialisation simple and avoids lazy-loading surprises.

Only the four scores are persisted, not the skill lists. `GET /api/match/{id}` therefore
returns scores only — re-deriving the lists would mean re-running paid AI calls, and
inventing them is not an option.

---

## Environment variables

Copy [`backend/.env.example`](backend/.env.example) and fill in your own values.
**Never commit real keys.** `.env` is git-ignored.

| Variable | Required | Purpose |
|---|---|---|
|  `GEMINI_API_KEY` | Yes | Used by Spring AI for both chat and embeddings |
| `DB_USERNAME` | No | MySQL user, defaults to `root` |
| `DB_PASSWORD` | Yes, if your MySQL user has one | MySQL password |

Set them for the current PowerShell session:

```powershell
$env:GEMINI_API_KEY="your-gemini-key-here"
$env:DB_PASSWORD="your-mysql-password"
```

Or permanently — reopen the terminal afterwards:

```powershell
setx GEMINI_API_KEY "your-gemini-key-here"
```

The key is read by the backend at startup and is **never sent to the browser**. The React
app only ever talks to this application's own API.

### Getting a Gemini key

1. Go to https://aistudio.google.com/apikey
2. Sign in with a Google account
3. Click **Create API key** and copy it

The free tier covers both the chat model and the embedding model, and no payment method
is required.

> **Privacy note.** Google's free tier states that content may be used to improve their
> products. This application sends resume text to the model, so on the free tier avoid
> uploading a real resume containing personal details — the included
> `backend/sample-data/sample-resume.pdf` is fictional and safe to use. Paid tiers do not
> train on submitted content.

### Switching AI provider

The provider is configuration, not code. `LlmAnalysisService` and `EmbeddingService` are
interfaces; the Spring AI implementation behind them talks to whichever OpenAI-compatible
endpoint is configured. No controller, scoring, matching, or prompt code names a provider.

To use OpenAI instead of Gemini:

```powershell
$env:OPENAI_API_KEY="sk-your-key-here"
mvn spring-boot:run "-Dspring-boot.run.profiles=openai"
```

That profile lives in
[`application-openai.properties`](backend/src/main/resources/application-openai.properties)
and changes only the base URL, the request paths, and the model names. OpenAI is a paid
API and needs billing credit on the account; Gemini's free tier does not.

To point at any other OpenAI-compatible provider, or a locally hosted model, copy that
profile and change the same four values.

---

## How to run

### Prerequisites

- JDK 17 or newer (developed on JDK 21, compiled to Java 17 bytecode)
- Maven 3.9+
- MySQL 8 running on `localhost:3306`
- Node.js 18+
- A Google Gemini API key from https://aistudio.google.com/apikey (free, no card needed)

### 1. Start MySQL

On Windows, from an **Administrator** PowerShell:

```powershell
net start MYSQL80
```

The database itself is created automatically — the JDBC URL includes
`createDatabaseIfNotExist=true`.

### 2. Start the backend

```powershell
$env:GEMINI_API_KEY="your-gemini-key-here"
$env:DB_PASSWORD="your-mysql-password"
cd backend
mvn spring-boot:run
```

Runs on `http://localhost:8080`. Swagger UI at `http://localhost:8080/swagger-ui.html`.

### 3. Start the frontend

In a second terminal:

```powershell
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`. Vite proxies `/api` to port 8080, so no CORS configuration
is needed in development.

### 4. Try it

A sample resume PDF is included at `backend/sample-data/sample-resume.pdf`. Choose it,
paste a real job description, and click **Analyze Match**.

The full run makes several AI calls and takes roughly 15–30 seconds.

### Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| `Communications link failure` | MySQL not running | `net start MYSQL80` as Administrator |
| `Access denied for user 'root'` | `DB_PASSWORD` unset or wrong | Set it in the same terminal you run Maven from |
| 502 with "AI service could not..." | Key unset, invalid, or  rejected | Set `GEMINI_API_KEY`, then **restart** the backend |
| `Port 8080 was already in use` | Something else on 8080 | Change `server.port` in `application.properties` |
| 400 "No readable text" on your resume | Your PDF is a scanned image | Use a text-based PDF; OCR is out of scope |
| Semantic score lower than expected | Rescaling is working as designed | See the rescaling table above |

---

## Testing

```powershell
cd backend
mvn test
```

**180 tests, all passing.** No test calls a live AI API, so the suite is fast, free, and
deterministic.

| Area | Tests | What is covered |
|---|---|---|
| PDF parsing | 8 | Valid PDF, empty, null, non-PDF disguised as `.pdf`, corrupt body, blank scan, password-protected, whitespace handling |
| Skill normalisation | 40 | ~30 alias mappings, unknown skills preserved, false matches prevented, determinism |
| Cosine similarity | 10 | Identical, scaled, perpendicular, opposite, hand-worked example, symmetry, overflow, zero vector, dimension mismatch |
| Semantic scoring | 14 | Rescale table, clamping, NaN handling, config validation |
| Embeddings | 9 | Batching, ordering, blank input, empty vector, dimension mismatch, credential leak prevention |
| LLM analysis | 9 | Structured binding, cleaning, missing fields, malformed output, provider failure, prompt content |
| LLM generation | 13 | Typed recommendations, type and difficulty normalisation, empty-result failure, no padding |
| Skill/keyword matching | 20 | Matched/missing split, variations, false-match prevention, plural handling, acronym safety |
| Match scoring | 13 | Weighted formula, categorisation, persistence, determinism, 404 before AI calls, no persistence on failure |
| Controllers | 19 | Success and every documented error path |
| OpenAPI docs | 13 | All endpoints documented, error responses published, no secrets leaked |
| Context | 2 | Application starts, entities persist, AI beans wire up |

### Testing approach

**AI is mocked at the model boundary, not at the service boundary.** `LlmAnalysisServiceTest`
mocks Spring AI's `ChatModel` but lets the real `ChatClient` and the real
`BeanOutputConverter` run — so the structured-output binding under test is the production
code path, not a stand-in for it.

**Tests use real PDFs.** `TestPdfFactory` builds genuine PDF bytes with PDFBox, including
an encrypted one and a blank-page scan, rather than relying on checked-in fixtures.

**Credential leaks are tested.** Several tests simulate a provider error containing
`sk-abc123secret` and assert the client-facing message contains no `sk-`, no `401`, and
no `Unauthorized`.

**H2 in MySQL-compatibility mode** backs the integration tests, so `mvn test` never needs
a running MySQL server.

---

## Screenshots

### Home — upload a resume and paste a job description

![Upload form](docs/screenshot-home.png)

### API documentation — Swagger UI

All six endpoints, each documented with its request, response, and every error it can
return. Available at `http://localhost:8080/swagger-ui.html` when the backend is running.

![Swagger UI](docs/screenshot-swagger.png)

### The match score, with its working shown

![Match score and breakdown](docs/screenshot-score.png)

This is the heart of the project. The score is not a number the model produced — it is
arithmetic the application performed, and the panel shows every input to it:

```
40.3 = (20.6 x 0.50) + (66.7 x 0.30) + (50.0 x 0.20)

raw cosine similarity  0.6826, rescaled so 0.6 maps to 0% and 1.0 maps to 100%
required skills        2 of 3 found
keywords               2 of 4 found
```

Anyone can check that sum by hand, and the same resume and job will produce the same
number every time. That is what "explainable" means here, and it is why the LLM is
forbidden from scoring anything.

### A real result

Running the included `backend/sample-data/sample-resume.pdf` against a Java backend job
description produces:

```
AI JOB MATCH SCORE          50%

Semantic similarity         40%     (50% of the final score)
Required skill match        75%     (30% of the final score)
Keyword match               40%     (20% of the final score)

MATCHING SKILLS             ✓ Java  ✓ Spring Boot  ✓ REST API  ✓ Selenium  ✓ JUnit
MISSING REQUIRED SKILLS     ✗ SQL
MISSING PREFERRED SKILLS    ✗ Docker  ✗ AWS
IMPORTANT MISSING KEYWORDS  ✗ Microservices  ✗ Agile  ✗ Code reviews
```

A mid-range score here is the honest answer, not a failure: the sample resume genuinely
does not evidence SQL, Docker, or AWS. A tool that reported 90% for this pairing would be
flattering the candidate rather than helping them.

The recommendations that accompany it stay on the right side of the honesty line:

| Type | Advice |
|---|---|
| `HIGHLIGHT EXISTING EXPERIENCE` | Move MySQL and Spring Data JPA out of the general skills list and highlight the relational database and query-tuning work under experience |
| `HIGHLIGHT EXISTING EXPERIENCE` | Incorporate "Agile" and "Microservices" into experience bullets *if you practised them* |
| `SKILL TO LEARN` | Gain hands-on experience with Docker containerization |
| `SKILL TO LEARN` | Familiarise yourself with core AWS services such as EC2 or RDS |

Nothing suggests adding an unearned skill. Skills the resume already evidences are framed
as "present this better"; skills it does not are framed as "learn this".

> **More screenshots to add.** Capture with `Windows + Shift + S`, then run
> `.\save-shot.ps1 <name>` from the project root to save straight into `docs/`.
> Remaining: `home` (the upload form), `score` (expand *"How this score was calculated"*
> first), `skills`, and `recommendations`.

---

## Design decisions worth defending

**The LLM is never asked for a score.** Every prompt explicitly forbids assigning a rating.
Scores come from a formula in `MatchService` that anyone can read and reproduce. This is
the difference between an AI application and a wrapper around a chat endpoint.

**Skill matching is a hand-written alias table, not an AI judgement.** Determinism and
auditability matter more here than coverage. An LLM asked "are these the same skill?"
gives an answer that cannot be reproduced or pointed at in code.

**Failures are loud.** A PDF with no text layer is rejected rather than passed downstream
as an empty string. A malformed AI response raises an exception rather than yielding an
empty list that would silently score 0%. Zero recommendations is a 502, not an empty
success.

**Errors never leak internals.** One `@RestControllerAdvice` maps every exception to the
same JSON shape. Provider errors are logged in full server-side and reported generically
to the client, so a key fragment in an upstream error message can never reach the browser.

**Recommendations distinguish "highlight" from "learn".** Each is typed
`HIGHLIGHT_EXISTING` or `SKILL_TO_LEARN`, the prompt states the honesty rule as its
first constraint, and unrecognised types default to `SKILL_TO_LEARN` — the cautious
choice, since it never claims the candidate already has something.

**Acronyms are never stemmed during keyword matching.** Plural tolerance lets "REST API"
find "REST APIs", but naively stripping the S from "AWS" leaves "AW", which would match
the word "awe" and credit cloud experience nobody claimed. There is a test for exactly
that.

---

## Future improvements

Deliberately **not** implemented, to keep the MVP focused on features that work:

- **RAG (Retrieval-Augmented Generation)** — ground recommendations in a corpus of strong
  resumes for the target role
- **Vector database** — pgvector or Qdrant to store embeddings and support "find the jobs
  that best match this resume" across many postings
- **GitHub profile analysis** — corroborate claimed skills against actual repository
  contents
- **Job portal integration** — pull descriptions directly from LinkedIn or Indeed
- **Authentication** — user accounts with a history of past matches
- **Docker** — containerise the app and MySQL with Compose
- **CI/CD** — GitHub Actions running the test suite on every push
- **OCR** — Tesseract so scanned resumes work
- **Score calibration** — validate the cosine floor against a labelled dataset rather than
  a reasoned default

---

## Licence

MIT

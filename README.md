# Tejas Financial Planner (Java / Spring Boot)

Financial planning service built with Java 21, Spring Boot 3.5, Maven and PostgreSQL.
It takes a customer's income, expenses, insurance and goals, calculates a financial plan,
returns it as JSON and produces a branded PDF report that can be stored on S3 and emailed.

## Project structure

Standard Spring layers under `src/main/java/com/tejas/financialplanner/` (tests mirror it):

| Package | Holds |
|---|---|
| `controller/` | REST endpoints (`ReportController`, `EmailController`, `HealthController`, `HomeController`, `LocalPdfController`) |
| `service/report/` | Report flow: `ReportService`, background `ReportPdfJob`, request reading |
| `service/planning/` | Planning engine, request parser and normalizer |
| `service/pdf/`, `service/mail/`, `service/storage/` | PDF generation, email sending, S3 / local file storage |
| `repository/` | Spring Data JPA repositories |
| `entity/` | JPA entities; Hibernate creates the tables from them |
| `dto/request/`, `dto/response/` | Request and response models |
| `mapper/` | Request → entity and engine output → response mapping |
| `validation/` | Request validation rules |
| `exception/` | Exceptions and the global `ApiExceptionHandler` |
| `security/` | API key, IP allow-list, rate limit, signed links, headers; `security/crypto/` encrypts personal data |
| `config/` | Spring configuration and `TejasProperties` |
| `util/` | Small helpers (number, date and text formatting, masking, paths) |

Other folders:

| Folder | Holds |
|---|---|
| `src/main/resources/` | `application.yml`, logo, fonts and email template |
| `src/test/resources/golden/` | Expected engine results used by `GoldenMasterTest` |
| `docs/` | API and Validation Word documents, Postman collection |
| `tools/` | Generators: Postman + Word docs (`tools/postman`, `tools/docs`), logo (`tools/brand`) |

## Build and test

```bash
mvn test
```

Runs the unit tests and enforces at least 85% line **and** branch coverage
(JaCoCo). Report: `target/site/jacoco/index.html`.

```bash
mvn verify
```

Also runs the PostgreSQL integration tests (`*IT.java`), which need a running
Docker daemon for Testcontainers.

`mvn clean` deletes `target/`, including PDFs saved there by the `local` profile.

## SonarQube

Coverage is read from `target/site/jacoco/jacoco.xml`. The server URL and
token come from the environment, never from the POM:

```bash
SONAR_HOST_URL=<your server> SONAR_TOKEN=<your token> mvn verify sonar:sonar
```

`sonar.qualitygate.wait=true` makes the build fail if the quality gate fails.
Set the gate's coverage condition to 85% on the SonarQube server.

## Configuration

All settings are environment variables; `src/main/resources/application.yml` lists every
one with its default. They bind to
`TejasProperties` (`tejas.*` in `application.yml`) and are validated at
startup, so a bad value stops the application with a clear message.

Rules checked at startup:
- `SECURITY_ENABLED` defaults to `true`; `API_KEY` and a `REPORT_SIGNING_SECRET`
  of at least 32 characters are then required.
- Malformed `IP_WHITELIST` / `TRUSTED_PROXIES` entries are rejected.
- Plain SMTP is refused: `TEJAS_SMTP_USE_TLS` or `TEJAS_SMTP_USE_SSL` must be true.
- S3 keys are optional; leave both empty to use the AWS default credential chain.
- `PII_ENCRYPTION_KEY_ID` and `PII_ENCRYPTION_KEY` (base64 AES-256) are required.
  Load the key from the secrets manager; never commit it.
- Put secrets (`DB_PASSWORD`, `PII_ENCRYPTION_KEY`, `API_KEY`, `REPORT_SIGNING_SECRET`,
  SMTP and S3 keys) only in environment variables or the IDE run configuration, never in
  `application.yml` or any other tracked file. `.gitignore` already excludes `.env*`
  (except `.env.example`), key files and Postman environment files.
- `REPORT_EMAIL_ENABLED` (default `false`) emails the PDF from the
  `/report-json` background job.
- Secrets are redacted in `toString()`.

## Run locally

Set the variables from `application.yml` in your shell (or the IDE run configuration), then:

```bash
mvn spring-boot:run
```

The default port is `8081` (`APP_PORT`), so the base URL is `http://localhost:8081`.

- Health: `GET /tejas-financial-planner/health` (also `/health`)
- API (all need `X-API-Key` when `SECURITY_ENABLED=true`):
  - `POST /api/tejas-financial-planner/report-json` (needs `X-User-ID`)
  - `POST /api/tejas-financial-planner/report-pdf-direct` (needs `X-User-ID`)
  - `POST /api/tejas-financial-planner/report`
  - `GET /api/tejas-financial-planner/reports` (needs `X-User-ID`)
  - `GET /api/tejas-financial-planner/reports/{key}`: signed link instead of the API key
  - `GET /api/tejas-financial-planner/smtp-status`, `POST .../test-email`: also IP allow-list
- Swagger UI: `/tejas-financial-planner/apidocs`
- OpenAPI JSON: `/tejas-financial-planner/openapi.json`

## Test locally (no S3, no email)

The `local` profile saves PDFs under `target/local-reports/local-reports/` instead of S3,
never connects to SMTP, turns the API key off, and adds an endpoint that
returns the PDF directly. It refuses to start with `ENV=production`.
PostgreSQL is still needed.

1. Point the app at a PostgreSQL database you already have (Hibernate creates the tables):

   ```bash
   export DB_HOST=localhost DB_PORT=5432 DB_NAME=financial_planner DB_USER=planner DB_SSLMODE=disable
   export DB_PASSWORD=...   # that database user's password
   ```

2. Create a local encryption key. Keep the same key between runs, or rows
   saved earlier cannot be read:

   ```bash
   export PII_ENCRYPTION_KEY_ID=local
   export PII_ENCRYPTION_KEY=$(openssl rand -base64 32)
   ```

3. Start the application from the same terminal:

   ```bash
   SPRING_PROFILES_ACTIVE=local mvn spring-boot:run
   ```

4. Download a PDF: in Postman, send "9. Local PDF Download (local profile only)" with
   "Send and Download". Or use Swagger UI at `http://localhost:8081/tejas-financial-planner/apidocs`
   ("Local testing" section, then "Download file").

The other endpoints also work locally: `/report-json` (send `X-User-ID: 1`)
saves the PDF to `target/local-reports/local-reports/`, and `/reports` lists it.
The folder can be changed with `LOCAL_REPORTS_DIR`.

## API documentation and Postman

- [docs/Tejas_Financial_Planner_API.docx](docs/Tejas_Financial_Planner_API.docx): endpoints, headers, responses and error codes.
- [docs/Tejas_Financial_Planner_Validation.docx](docs/Tejas_Financial_Planner_Validation.docx): every request rule and its exact message.
- [docs/postman/](docs/postman/): the Postman collection. Its variables are set for local
  testing (`baseUrl` = `http://localhost:8081`, `userId` = `1`, sent as the `X-User-ID`
  header; `apiKey` empty). For another
  server, edit `baseUrl` and type the real `apiKey` in Postman's collection variables; never
  save a real key into the file. Run the "Validation (every rule)" folder with the Collection
  Runner: each request should return `400 VAL_001` with the expected message.

The collection and both Word documents are generated from
`tools/postman/generate_collection.py` (Python 3, standard library only). The API document's text is in
`tools/docs/api_document.py`; `tools/docs/docx_writer.py` writes the Word files. After changing a
validation rule, update the cases there and run `python3 tools/postman/generate_collection.py`.
`PostmanCollectionTest` fails the build if a documented message no longer matches the code.
The example request, used by the Word document and by the Postman report requests, is
`tools/docs/examples/report-request.json`: `create_your_own` mode, married with one child,
income 1,00,000 / expenses 35,000 / savings 55,000 a month, existing life, health, critical
and personal cover, and 14 goals (8 instant, 4 short-term, retirement and wealth). Its name,
phone, email, city and birth dates are synthetic; never put a real customer's details there.
The example request and its report-json response are in `tools/docs/examples/`;
`ApiDocumentExamplesTest` fails if the engine's real response changes. After an intended engine change, run
`mvn test -Dtest=ApiDocumentExamplesTest -Ddocs.regenerate=true`, then rerun the generator.

## Database

Hibernate creates the schema from the entities in `entity/` at startup
(`spring.jpa.hibernate.ddl-auto: update`); no separate SQL scripts are needed. The
entities also declare the check rules, unique keys, indexes, the goals-to-report foreign key with `ON DELETE CASCADE`, database
defaults, and a `PII ...` comment on every encrypted column.

Personal-data columns and payloads are `text`, because the application stores them
encrypted (AES-256-GCM, `enc:v1:<keyId>:...`).

What `update` does not do:

- It never drops or renames anything, and never changes the type of an existing column.
- `created_at` / `updated_at` are set by Hibernate from the database clock when a row is
  saved through JPA, so an `UPDATE` run by hand does not refresh `updated_at`.
- It cannot create GIN indexes, so the JSON columns have none.
- Check constraints and comments are only added when Hibernate creates a table, not
  when the table already exists.

## Golden master

`src/test/resources/golden/engine_cases.json` holds the expected engine results for
synthetic requests; `GoldenMasterTest` checks the planning engine against it.

## Branding

The service is branded **Tejas Financial Planner**. The logo is
`src/main/resources/brand/tejas-logo.png` (used in the PDF header; override with
`TEJAS_LOGO_PATH`). It is drawn by `tools/brand/MakeLogo.java`; to change it, edit that
file and run `java tools/brand/MakeLogo.java` from the project root.

## Security and behaviour

Request handling:

- Numbers: `Inf`, `NaN` and underscores (`1_000`) are rejected.
- Email: only a bare address (`name@domain`) is accepted.
- Assumption ranges are checked in a fixed order, so the same request always reports
  the same first error.
- JSON field names must match exactly.

Report endpoints:

- An API key (`X-API-Key`) is required when `SECURITY_ENABLED=true`.
- `X-User-ID` is required on `/report-json`, `/report-pdf-direct` and `/reports`, and
  `/reports` lists only that user's reports.
- `/reports` masks `contact` and `email`.
- PDF object keys contain the report id and a random part, never the customer's name.
- Download links are signed and expire; `/report` and `/report-pdf-direct` return the
  signed link, not the raw S3 URL. Error bodies never include internal error text.
- `smtp-status` never shows the password and masks an email username.
- Client IP for rate limits and the allow-list comes from `X-Forwarded-For` only when
  the direct peer is in `TRUSTED_PROXIES`.
- Background PDF jobs run on a bounded pool (4 threads, queue 100); a full queue is
  recorded on the report row. SMTP (10 s connect/read, 30 s write) and S3 (60 s) calls
  have timeouts.
- Rate limits are per instance, in memory.

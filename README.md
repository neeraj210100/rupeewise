# RupeeWise

AI-powered personal finance manager for Indian users: income, expenses, budgets, savings goals,
subscriptions and a financial health score on one dashboard. All amounts are in INR (₹) with Indian
digit grouping, and "today" is evaluated in IST.

**Stack:** Java 21, Spring Boot 3.4, Spring Security (JWT), Spring Data JPA, PostgreSQL + Flyway,
Redis cache, plain HTML/CSS/JS frontend (Chart.js) served by the same app.

## Run it

Zero setup (in-memory H2, in-process cache, no Redis/Postgres needed):

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

With Neon (Postgres) and Redis:

```bash
neon link --project-id withered-credit-14722958 --org-id org-purple-sun-71220832   # only if .env.local is missing
neon env pull                       # writes DATABASE_URL to .env.local (git-ignored, read automatically)
docker compose up -d redis          # local Redis; set REDIS_URL for a hosted cache
export JWT_SECRET="$(openssl rand -base64 48)"   # required for any real deployment
mvn spring-boot:run
```

Open http://localhost:8080, create an account, then press **Load sample data** to explore.

Run the tests: `mvn test` (uses the `dev` profile).

## Configuration (environment variables)

| Variable | Default | Purpose |
|---|---|---|
| `DATABASE_URL` | — (from `.env.local`, written by `neon init`) | Neon Postgres connection URL (`postgresql://…`); parsed into JDBC settings by `NeonDataSourceConfig` |
| `REDIS_URL` | `redis://localhost:6379` | cache (`redis://` or `rediss://`) |
| `REDIS_TIMEOUT`, `REDIS_CONNECT_TIMEOUT` | `5000ms`, `5s` | cache timeouts |
| `JWT_SECRET` | insecure placeholder | HMAC key, at least 32 chars. **Always set it.** |
| `JWT_EXPIRY_MINUTES` | `1440` | token lifetime |
| `CORS_ORIGINS` | empty | comma separated origins, only if the UI is hosted elsewhere |

## API (all under `/api`, JWT bearer token except `/auth/*`)

| Method & path | Description |
|---|---|
| `POST /auth/register`, `POST /auth/login` | returns `{token, user}` |
| `GET /me` | current user |
| `GET/POST /transactions`, `PUT/DELETE /transactions/{id}` | filters: `month=YYYY-MM`, `type`, `category`, `q` |
| `GET /transactions/suggest-category?description=` | smart category for a description |
| `GET /budgets?month=`, `PUT /budgets`, `DELETE /budgets/{id}` | one budget per category (PUT upserts) |
| `GET/POST /goals`, `PUT/DELETE /goals/{id}`, `POST /goals/{id}/contribute` | savings goals |
| `GET/POST /subscriptions`, `PUT/DELETE /subscriptions/{id}` | recurring charges |
| `POST /statements/parse` (multipart `file`, optional `password`) | reads a statement PDF and returns the transactions found, **saves nothing** |
| `POST /statements/import` | saves the rows the user reviewed: `{items:[{date, description, amount, type, category, paymentMode}]}` |
| `GET /dashboard?month=` | totals, category breakdown, 6-month trend, budgets, health score (cached in Redis) |
| `GET /insights` | personalised insights for the current month (cached in Redis) |
| `GET /meta/categories`, `POST /demo/seed` | category list; fill an empty account with sample data |

## Bank statement import (PDF)

Transactions page, **Import statement**: upload a statement PDF, review the rows, then import.

- Works with text-based PDFs (savings accounts and credit cards) downloaded from a bank's app or website.
  Password-protected PDFs are supported: the password is used once to open the file and never stored.
- Rows are read from the PDF text (Apache PDFBox). Debit vs credit is decided from an explicit Dr/Cr marker, else from the
  change in running balance, else from keywords like "CR" or "salary". Categories use the same smart categoriser as manual entry.
- Rows matching an existing transaction (same date, type and amount) are flagged and unticked, so importing the same
  statement twice does not double count.
- Limits: 10 MB, 200 pages, 2000 transactions per import. Uploads are held in memory only.
- **Not supported:** scanned/image PDFs (no OCR). Bank layouts differ, so the parser targets common structure rather than a
  fixed template; that is why the review step exists. If a bank's layout is not read correctly, the unit tests in
  `StatementParserTest` show how to add a sample and adjust `StatementParser`.

## How the "AI" works

Insights, categorisation and scoring run locally in the backend, with no external model calls and no
data leaving your server:

- **Smart categorisation** - keyword rules for Indian merchants and UPI remarks (Swiggy, Zomato, BigBasket,
  Jio, IRCTC, Zerodha SIP, ...), matched on word boundaries.
- **Financial health score (0-100)** - savings rate (40), budget discipline (30), subscription load (15),
  spending trend vs last month (15).
- **Insights** - overspending, low savings, budget alerts, category concentration, 50-30-20 needs check,
  month-on-month change, end-of-month projection, subscription load and upcoming renewals.

`InsightService` is the single place to plug in an LLM later if you want natural-language advice.

## Design notes

- Money is `NUMERIC(14,2)` / `BigDecimal` throughout; every query is scoped to the authenticated user id.
- Passwords are BCrypt hashed; login does a constant-work hash check so unknown emails are not distinguishable by timing.
- Dashboard and insights are cached per user and evicted on any write (`@CacheEvict`). TTL is 10 minutes.
- The frontend escapes all user-provided text before rendering. The JWT is kept in `localStorage`;
  for a hardened production setup consider moving it to an HttpOnly cookie and adding CSRF protection.
- Not included yet: refresh tokens, login rate limiting, bank/SMS import, multi-currency.

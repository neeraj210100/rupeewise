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

With PostgreSQL and Redis:

```bash
docker compose up -d
export JWT_SECRET="$(openssl rand -base64 48)"   # required for any real deployment
mvn spring-boot:run
```

Open http://localhost:8080, create an account, then press **Load sample data** to explore.

Run the tests: `mvn test` (uses the `dev` profile).

## Configuration (environment variables)

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | local Postgres | database |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` | `localhost`, `6379` | cache |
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
| `GET /dashboard?month=` | totals, category breakdown, 6-month trend, budgets, health score (cached in Redis) |
| `GET /insights` | personalised insights for the current month (cached in Redis) |
| `GET /meta/categories`, `POST /demo/seed` | category list; fill an empty account with sample data |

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

# Rota Clara

An English-language outdoor storefront built with Angular, Java and PostgreSQL. The demo follows a shopper from the searchable catalog to a simulated checkout and a saved receipt.

![Rota Clara storefront](docs/storefront.webp)

## Search and checkout verification

```mermaid
flowchart LR
 A[Angular] --> B[Spring Boot] --> C[PostgreSQL trigram search]
 B --> D[Idempotent checkout] --> E[Inventory and receipt]
```

The Flyway migration requires pg_trgm. Search escapes wildcards so a literal percent or underscore keeps its original meaning. The [query comparison](benchmarks/catalog.json) used a temporary 50,000-row PostgreSQL catalog and the same 100 expected matches. After ten warm-ups, p95 across 100 queries fell from 38.93 to 0.60 ms with a GIN trigram index. Index maintenance adds storage and write costs. Run `python benchmarks/catalog.py` with psycopg 3 and BENCH_DB pointing at a disposable PostgreSQL database.

The [HTTP run](benchmarks/local.json) separately measured 240 requests to the four-item demo catalog. The checkout smoke test checks 32 concurrent retries with one key, the original receipt, overselling protection and rollback. Run `python scripts/smoke.py` on a fresh demo database.

## Try it locally

For a native setup, use Java 21, Maven, PostgreSQL and Node.js 22. In PostgreSQL, create the `market` role with the password `market-local-demo` and a database named `market` owned by that role. Run the API and storefront in separate terminals:

```bash
mvn -B -f backend/pom.xml spring-boot:run
```

```bash
cd frontend
npm ci
npm start -- --port 4180
```

### Optional container setup

With Docker and the Compose plugin running:

```bash
docker compose up --build
```

Open [the storefront](http://127.0.0.1:4180). Browse by category, add a product, choose **Place demo order**, and reopen the receipt through **Last order**. No account, personal information or payment is required. The catalog is seeded by Flyway and PostgreSQL keeps orders and inventory across ordinary container restarts.

## Architecture

| Layer | Implementation |
| --- | --- |
| Storefront | Angular and TypeScript, with signals for local state and RxJS `switchMap` to cancel stale catalog requests |
| API | Java 21 and Spring Boot, with Jakarta validation, REST endpoints and JDBC |
| Data | PostgreSQL and Flyway migrations, with integer-cent prices and order-line snapshots |
| Runtime | Docker Compose and Nginx reverse proxy |
| Verification | Node's test runner, a Python integration suite and GitHub Actions |

| Method | Route | Behavior |
| --- | --- | --- |
| GET | `/api/products?q=lantern&category=Camping&sort=price-asc` | Search, category filtering and sorting |
| GET | `/api/categories` | Return available categories |
| POST | `/api/orders` | Create a simulated order with a UUID `Idempotency-Key` header and an `items` array of SKU and quantity pairs |
| GET | `/api/orders/{id}` | Return a saved order by its UUID |

### Checkout guarantees

The backend calculates prices from the catalog and updates stock inside the same database transaction that writes the receipt. Checkout takes product row locks in SKU order. Two requests for the last available units cannot both succeed, and an insufficient item rolls back the entire order. An identical retry with the same key returns the original receipt. Reusing the key for a different cart returns HTTP 409.

This demo is modeled as a single-store catalog. It uses seeded products and simulated orders without external fulfillment or payment services.

## Tests

`npm test` in `frontend` tests cart restoration, stock limits and deterministic request bodies. The frontend container runs these tests before building the application. The integration suite runs against the full stack with a fresh seeded database and covers filtering, static media, validation, receipts, repeat submissions, rollback and concurrent stock claims.

```bash
MARKET_PORT=4181 docker compose -p rota-clara-test up --build -d
MARKET_URL=http://127.0.0.1:4181 python3 scripts/smoke.py
docker compose -p rota-clara-test down --volumes
```

See [photo credits](frontend/public/credits.html) for the image sources.

The storefront uses motion and word highlighting adapted from the design-taste-frontend kit.

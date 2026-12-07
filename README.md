# WoW: Forever Auction House Price Tracker

[![CI](https://github.com/jasonz-li/wow-ah-tracker/actions/workflows/ci.yml/badge.svg)](https://github.com/jasonz-li/wow-ah-tracker/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F)
![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-336791)
![Redis 7](https://img.shields.io/badge/Redis-7-DC382D)
![AWS](https://img.shields.io/badge/AWS-EC2%20%2B%20RDS-FF9900)

A Spring Boot service that collects **World of Warcraft: Forever** auction house
prices from the Battle.net API every hour, keeps their history in PostgreSQL, and
serves them through a REST API. It flags whether an item is cheap or expensive
compared to its usual price, and whether it's worth more on the auction house or
at a vendor.

**Live demo** (AWS EC2 + RDS):
[`/houses`](http://3.145.89.15:8080/houses) ·
[`/items/2447/current?house=113`](http://3.145.89.15:8080/items/2447/current?house=113) ·
[`/actuator/health`](http://3.145.89.15:8080/actuator/health)

> The demo runs on AWS's free plan and may be offline after it ends.

---

## Why

In-game addons show auction prices in item tooltips, but only from the last time
you visited the auction house, so out in the world the prices go stale. This
service keeps prices fresh around the clock. WoW addons can't make HTTP calls, so
a small desktop updater downloads the prices into the included **AHTracker addon**'s
data file (the same approach TradeSkillMaster uses), and they appear in tooltips
after a `/reload`.

## Features

- **Hourly ingest** of all three WoW: Forever auction houses of a ruleset
  (Alliance, Horde, Blackwater/neutral): commodities and gear, ~530k listings per run
- **Per-item statistics** per snapshot: min, market price (cheapest 10% of units),
  weighted average, weighted median, total quantity
- **Buy/sell signal**: current market price vs. its 7-day and 30-day average
  (`GOOD_TIME_TO_BUY` at ≥10% below, `GOOD_TIME_TO_SELL` at ≥10% above)
- **Vendor vs. auction house**: which pays more after the auction house's 5% cut
- **Bulk export** of a whole auction house in one response for the addon updater,
  cached in Redis and gzip-compressed (439 KB → 71 KB)
- Item names and vendor prices from Blizzard's Item API, with name search
- **In-game addon + desktop updater**: tooltip prices for your faction's and the
  neutral auction house, red/green % vs. the usual price, and a vendor-or-AH tip
- Health check, CI on every push, Docker images, AWS deployment

## Architecture

```mermaid
flowchart LR
    BN["Battle.net API<br/>(OAuth2 + Game Data)"]

    subgraph EC2["AWS EC2 (Docker)"]
        direction TB
        JOBS["Scheduled jobs<br/>ingest · item metadata · retention"]
        API["REST API<br/>Spring MVC"]
        REDIS[("Redis<br/>export cache")]
    end

    RDS[("AWS RDS<br/>PostgreSQL 16")]
    CLIENT["Clients<br/>addon updater · browser"]
    GH["GitHub Actions<br/>test → build → publish"]
    GHCR["ghcr.io<br/>Docker image"]

    BN -- "commodities + gear<br/>every 15 min (If-Modified-Since)" --> JOBS
    JOBS -- "aggregated snapshot<br/>(one transaction)" --> RDS
    API -- "SQL" --> RDS
    API <-->|"@Cacheable"| REDIS
    CLIENT -- "HTTP :8080" --> API
    GH -- "push to main" --> GHCR
    GHCR -- "docker compose pull" --> EC2
```

**One ingest run, per auction house:**

1. Ask Blizzard for the house's commodities with `If-Modified-Since`. If nothing
   changed, Blizzard answers `304 Not Modified` with no body, and the run ends.
2. Otherwise, download the gear listings too and merge both lists (~250k listings for a big house).
3. Aggregate in memory into one row per item (~7k rows).
4. Save the snapshot and its rows in **one transaction** with a JDBC batch insert.
5. Evict that house's cached export from Redis (after commit).

## Tech stack

| Tool | Used for |
|---|---|
| **Java 21, Spring Boot 3.5** | Web API, scheduling, validation, configuration |
| **Spring `RestClient`** | Battle.net OAuth2 client-credentials flow + Game Data API |
| **PostgreSQL 16 + Flyway** | Price history; versioned schema migrations (V1–V4) |
| **Spring Data JPA + JdbcTemplate** | JPA for simple entities, JDBC batches and hand-written SQL for bulk inserts and analytics |
| **Redis + Spring Cache** | Caching the bulk export per auction house |
| **JUnit 5, Mockito, AssertJ** | Unit tests and controller tests |
| **Testcontainers, RestAssured** | Integration tests against real Postgres + Redis, over real HTTP |
| **Docker, Docker Compose** | Multi-stage image, local stack, production stack |
| **GitHub Actions** | CI: tests + image build on every push, publish to ghcr.io on `main` |
| **AWS EC2 + RDS** | Hosting: app containers on EC2, managed Postgres on RDS |

## API

All prices are in **copper** (1 gold = 100 silver = 10,000 copper). Prices differ
per auction house, so price endpoints take `?house=` (see `/houses`).
Errors come back as RFC 7807 `application/problem+json`.

| Method & path | Description |
|---|---|
| `GET /houses` | Tracked auction houses with their newest snapshot |
| `GET /prices/export?house={id}` | Every item's latest price in one house (cached, gzip) |
| `GET /prices/addon-data.lua?houses=110,113,116` | The addon's data file: every house's prices as a Lua table |
| `GET /items/{id}/current?house={id}` | Latest prices, 7/30-day comparison, vendor comparison |
| `GET /items/{id}/history?house={id}&days=7` | One point per snapshot (`days` 1–90) |
| `GET /items/search?name=cloth` | Search items by name (2–50 characters) |
| `GET /actuator/health` | Health check |

<details>
<summary>Example: <code>GET /items/2447/current?house=113</code> (Peacebloom, Horde)</summary>

```json
{
  "itemId": 2447,
  "auctionHouseId": 113,
  "name": "Peacebloom",
  "quality": "COMMON",
  "asOf": "2026-12-07T22:04:45Z",
  "minPrice": 143,
  "marketPrice": 147,
  "medianPrice": 157,
  "totalQuantity": 7601,
  "vs7Days":  { "usualPrice": 147, "dataPoints": 1, "percentDifference": 0.0, "signal": "NOT_ENOUGH_DATA" },
  "vs30Days": { "usualPrice": 147, "dataPoints": 1, "percentDifference": 0.0, "signal": "NOT_ENOUGH_DATA" },
  "vendor": { "vendorSellPrice": 10, "auctionHouseAfterCut": 139, "bestPlaceToSell": "AUCTION_HOUSE", "extraCopper": 129 }
}
```
Signals stay `NOT_ENOUGH_DATA` until there are at least 24 snapshots (about a day) of history.
</details>

<details>
<summary>Example: <code>GET /prices/export?house=113</code></summary>

```json
{
  "auctionHouseId": 113,
  "snapshotTime": "2026-12-07T22:04:45Z",
  "itemCount": 7081,
  "items": [
    { "id": 25, "market": 10100, "min": 10100, "qty": 1, "usual7d": null },
    { "id": 35, "market": 1000,  "min": 1000,  "qty": 11, "usual7d": null }
  ]
}
```
Short field names keep the payload small for the updater.
</details>

## Running locally

**Requirements:** Docker Desktop, plus JDK 21 if you want to run outside Docker.
You need a free Battle.net API client from <https://develop.battle.net> (Client
credentials; any redirect URL).

```bash
git clone https://github.com/jasonz-li/wow-ah-tracker.git
cd wow-ah-tracker
cp .env.example .env          # fill in BLIZZARD_CLIENT_ID / SECRET and a DB password
docker compose up -d --build  # app + Postgres + Redis
```

Then open <http://localhost:8080/houses>. The first prices arrive within a minute
of startup, and item names fill in over the following minutes.

To run the app from your IDE instead: `docker compose up -d postgres redis`, then `./mvnw spring-boot:run`.

**Tests** (Docker must be running for the integration tests):

```bash
./mvnw verify
```

### Configuration

All settings come from environment variables (or a local `.env` file, which is
git-ignored). Secrets are never committed or baked into the image.

| Variable | Default | Meaning |
|---|---|---|
| `BLIZZARD_CLIENT_ID` / `BLIZZARD_CLIENT_SECRET` | – | Battle.net API credentials (required) |
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | local Postgres | JDBC connection |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | Redis |
| `AH_RULESET_ID` | `1` | WoW: Forever ruleset (1 PvP, 2 Normal, 3 Roleplay, 15 Roleplay PvP) |
| `AH_HOUSES` | `110,113,116` | Auction houses to track (US PvP Alliance, Horde, Blackwater) |
| `AH_RETENTION` | `P35D` | How long to keep price history |

## In-game addon

```
Peacebloom
AH Tracker                      25m ago
  Horde AH                1s 32c  -12%     <- red: cheaper than its 7-day average
  Blackwater AH           1s 40c  +17%     <- green: pricier than usual
  Vendor 10c                  sell on AH
```

1. Copy [`addon/AHTracker`](addon/AHTracker) into `World of Warcraft\_forever_\Interface\AddOns`.
2. Run the updater once (JDK 21, no build step needed):
   `java updater/AhTrackerUpdater.java` (finds the AddOns folder itself, or pass `--addons "<path>"`).
3. Optionally keep it fresh every 30 minutes: `powershell -ExecutionPolicy Bypass -File updater\install-task.ps1`.
4. In game: `/reload` loads new prices, and `/aht` shows what's loaded and how old it is.

The updater downloads `/prices/addon-data.lua` with gzip (~150 KB), checks it's a
complete AH Tracker file, and swaps it in atomically, so the game never reads a
half-written or error file.

## Testing

49 tests run on every push:

- **Unit tests** (JUnit 5, Mockito, AssertJ): the aggregation math (weighted median
  and percentile), buy/sell thresholds, vendor comparison, and the query service with mocked repositories.
- **Controller tests** (`@WebMvcTest`, MockMvc): request validation, 400/404 problem details.
- **Integration tests** (`@SpringBootTest` + **Testcontainers** + **RestAssured**):
  the full app against real Postgres and Redis containers, called over real HTTP.
  They cover Flyway migrations, batch inserts, the duplicate-snapshot guard,
  isolation between auction houses, per-house cache eviction in Redis, the
  retention job, and the ingest job with the Battle.net client mocked.
- **Addon tests** (LuaJ): the real `Core.lua` and the generated data file run in a
  Lua engine with a fake WoW API, checking the exact tooltip lines (faction
  choice, trend colors, vendor tip) without launching the game.

## Deployment

CI publishes the tested image to `ghcr.io/jasonz-li/wow-ah-tracker`. The server
runs it with [`docker-compose.prod.yml`](docker-compose.prod.yml) (app + Redis),
with the database on RDS in a security group that only the app server can reach.
Step-by-step guide, costs and troubleshooting: **[docs/aws-deployment.md](docs/aws-deployment.md)**.

## Design decisions

- **Store aggregates, not raw listings.** ~530k listings per hour shrink to ~18k
  item rows (~11 MB/hour). That's enough for every query the API answers.
- **Market price = cheapest 10% of units**, not the minimum or the average. One
  troll listing at 1 copper or a stack at 100× the price shouldn't move the number.
  Averages and medians are weighted by quantity, so a stack of 200 counts 200 times.
- **Conditional requests (`If-Modified-Since`).** The job polls every 15 minutes
  because Blizzard's update time drifts, but unchanged data costs one empty `304`.
- **All-or-nothing snapshots.** The snapshot row and its thousands of item rows are
  saved in one transaction, and a `UNIQUE (auction_house_id, last_modified)`
  constraint guarantees the same hour is never stored twice.
- **JDBC batch inserts instead of JPA** for item rows (1,000 per batch with
  `reWriteBatchedInserts`). JPA would track every row as an object and run a
  SELECT before each insert because of the composite key.
- **Flyway owns the schema.** Hibernate only validates it (`ddl-auto=validate`).
  Switching from retail WoW to WoW: Forever was a new migration (V4), not an edit
  to old ones, so every environment upgrades the same way.
- **Cache only what's expensive and changes rarely.** The export is the largest
  response and only changes once an hour per house, so it's cached in Redis per
  house and evicted when that house gets a new snapshot (transaction-aware, so
  after commit). If Redis is down, requests fall back to Postgres instead of failing.
- **Measured before optimizing.** Redis cut the export's average response time from
  32.9 ms to 22.6 ms in a local test. The remaining time is mostly JSON
  serialization, so gzip (−84% bytes) mattered more for the updater than the cache did.
- **Fail-safe jobs.** One failing auction house or one bad run is logged and retried
  next time. It never stops the scheduler or the other houses.
- **Fits a 1 GB server.** Measured peak memory (~400 MB per full ingest) informed
  the container limit (700 MB, heap sized from it with `MaxRAMPercentage`). A
  nightly retention job keeps the database under the 20 GB free tier.
- **Secrets only in the environment.** `.env` is git-ignored and docker-ignored.
  Configuration is validated at startup, so a missing secret fails fast with a
  clear message.

## Limitations and next steps

- Gear is grouped by item id, so random-suffix variants ("of the Bear" / "of the
  Monkey") share one price.
- About 40% of auction items are missing from Blizzard's WoW: Forever Item API.
  These show as "Unknown item N" until Blizzard adds them.
- The demo serves plain HTTP. Next would be a domain and HTTPS (e.g. Caddy with Let's Encrypt).
- The Battle.net WoW: Forever API isn't officially documented yet, and its paths
  changed around launch, so the client may need updates.

## Project layout

```
src/main/java/com/ahtracker/
├── addon/        builds the addon's Lua data file
├── api/          REST controllers, DTOs, error handling
├── battlenet/    OAuth2 token provider + Battle.net API client
├── config/       typed configuration, HTTP client, Redis cache, scheduling
├── export/       bulk price export (cached)
├── house/        auction houses
├── item/         item metadata sync, search, current price + history
├── pricing/      buy/sell signal calculation
└── snapshot/     ingest job, aggregation, storage, retention
src/main/resources/db/migration/   Flyway migrations V1–V4
addon/AHTracker/                   the WoW addon (Lua)
updater/                           desktop updater (single-file Java) + scheduled task
deploy/                            EC2 setup + deploy scripts
docs/aws-deployment.md             AWS guide
```

---

World of Warcraft and Battle.net are trademarks of Blizzard Entertainment. This
project isn't affiliated with Blizzard. Data comes from the public Battle.net API.

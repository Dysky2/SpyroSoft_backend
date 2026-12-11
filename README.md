# SpyroSoft backend

[![CI](https://github.com/Dysky2/SpyroSoft_backend/actions/workflows/ci.yml/badge.svg)](https://github.com/Dysky2/SpyroSoft_backend/actions/workflows/ci.yml)

Backend of a web app for electric car drivers in Great Britain: energy mix forecast,
the cleanest charging window and charger reservations.

Live app: http://51.68.140.22:10392

Frontend repository: https://github.com/Dysky2/SpyroSoft_frontend

## Running

Requirements: Java 21 and a PostgreSQL database (the schema is created by Flyway on start).

| Variable | Required | Default | Description |
|----------|----------|---------|-------------|
| `DB_URL` | yes | – | JDBC URL, e.g. `jdbc:postgresql://localhost:5432/spyrosoft` |
| `DB_USERNAME` | no | `spyrosoft` | database user |
| `DB_PASSWORD` | yes | – | database password |
| `CORS_ALLOWED_ORIGINS` | no | `http://localhost:5173` | frontend origins for local development |
| `CLIENT_COOKIE_SECURE` | no | `true` | set to `false` only when served over plain HTTP (not localhost) |

Locally the variables can be put in a `.env` file in this folder (it is git-ignored).

```bash
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

With Docker:

```bash
docker build -t spyrosoft-backend .
docker run --env-file .env -p 8080:8080 spyrosoft-backend
```

The API is on `http://localhost:8080/api`, health check on `/actuator/health`.

### Whole app with Docker Compose

This is how the app runs on the server: the database, backend and frontend in one Compose project,
with images pulled from GHCR (nothing is built on the server). The frontend's nginx serves the
static files and forwards `/api` to the backend, so the browser sees one origin.

```yaml
name: dysky_spyrosoft

services:
  dysky_spyrosoft_postgres:
    image: postgres:17-alpine
    restart: unless-stopped
    environment:
      POSTGRES_DB: spyrosoft
      POSTGRES_USER: spyrosoft
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:?Set POSTGRES_PASSWORD in .env}
    volumes:
      - dysky_spyrosoft_postgres_data:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U spyrosoft -d spyrosoft"]
      interval: 5s
      retries: 10

  dysky_spyrosoft_backend:
    image: ghcr.io/dysky2/spyrosoft_backend:latest
    restart: unless-stopped
    depends_on:
      dysky_spyrosoft_postgres:
        condition: service_healthy
    environment:
      DB_URL: jdbc:postgresql://dysky_spyrosoft_postgres:5432/spyrosoft
      DB_PASSWORD: ${POSTGRES_PASSWORD}
      CLIENT_COOKIE_SECURE: "false"   # the app is served over plain HTTP, see "No HTTPS"
    healthcheck:
      test: ["CMD-SHELL", "wget -qO- http://localhost:8080/actuator/health | grep -q UP"]
      interval: 10s
      retries: 10
      start_period: 40s

  dysky_spyrosoft_frontend:
    image: ghcr.io/dysky2/spyrosoft_frontend:latest
    restart: unless-stopped
    depends_on:
      dysky_spyrosoft_backend:
        condition: service_healthy
    ports:
      - "10392:80"   # the only port open to the internet

volumes:
  dysky_spyrosoft_postgres_data:
```

```bash
docker compose pull && docker compose up -d
```

## API

All paths start with `/api`. Times in requests and responses are UTC timestamps in ISO-8601
format (e.g. `2026-12-10T14:30:00Z`). Percentages are numbers from 0 to 100.

### Energy

#### `GET /api/energy/mix`

Average energy mix for today, tomorrow and the day after tomorrow. Days are counted in the
`Europe/London` time zone. `cleanEnergyPercent` is the sum of biomass, nuclear, hydro, wind and solar.

```json
[
  {
    "date": "2026-12-10",
    "cleanEnergyPercent": 58.4,
    "sources": {
      "biomass": 7.2, "coal": 0.0, "imports": 12.1, "gas": 24.3, "nuclear": 14.8,
      "other": 0.4, "hydro": 1.6, "solar": 2.1, "wind": 32.7
    },
    "intervalCount": 48
  }
]
```

The array always has 3 elements: today, tomorrow, the day after tomorrow. Percentages are rounded
to one decimal place. `intervalCount` is the number of half-hour intervals the averages are based on
(a full day has 48, or 46/50 on clock change days). The forecast usually ends during the day after
tomorrow, so that day has fewer intervals. A day with no data has `intervalCount: 0`,
`cleanEnergyPercent: null` and empty `sources`.

#### `GET /api/energy/charging-window?hours={hours}&from={from}`

The cleanest charging window in the forecast for the next 48 hours.

| Parameter | Required | Description |
|-----------|----------|-------------|
| `hours` | yes | charging time in full hours, 1–6 |
| `from` | no | earliest start of the window (UTC); defaults to now, a time in the past is replaced with now |

The window starts at the beginning of a half-hour interval, not earlier than `from`, and must fit
in the forecast (up to now + 48 h). It can cross midnight.

```json
{
  "start": "2026-12-11T01:00:00Z",
  "end": "2026-12-11T04:00:00Z",
  "cleanEnergyPercent": 71.3
}
```

### Chargers

#### `GET /api/chargers`

```json
[
  { "id": 1, "code": "LDN-01", "name": "King's Cross Rapid Hub", "location": "1 Pancras Square, London" }
]
```

Sorted by `code`.

#### `GET /api/chargers/{id}/reservations?from={from}&to={to}`

Booked slots of a charger for the calendar view: active reservations that overlap `[from, to)`,
sorted by start. It does not say who made them; `mine` is `true` only for the current client's own
reservations. `from` and `to` (UTC) are required, `to` must be after `from`, and the range can be
at most 31 days.

```json
[
  { "startTime": "2026-12-11T10:00:00Z", "endTime": "2026-12-11T12:30:00Z", "mine": true }
]
```

### Reservations

The client is identified by the `client_id` cookie. The backend sets it on the first request to
`/api/...` (`HttpOnly; Secure; SameSite=Lax; Path=/api`, valid for one year), and the browser sends it
back automatically. The frontend does not handle it at all; cross-origin calls need
`credentials: "include"`. A client sees and cancels only their own reservations.

#### `POST /api/reservations`

```json
{ "chargerId": 1, "startTime": "2026-12-11T10:30:00Z", "durationHours": 2 }
```

- `durationHours`: full hours, 1–6,
- `startTime`: on the hour or half past (`:00` or `:30`), not in the past,
- the end of a reservation is exclusive: 10:00–12:00 and 12:00–14:00 do not overlap.

Response `201 Created`:

```json
{
  "id": "3f2b8c1e-6a4d-4c4e-9a51-2d7f0e8b9c10",
  "chargerId": 1,
  "startTime": "2026-12-11T10:30:00Z",
  "endTime": "2026-12-11T12:30:00Z",
  "status": "ACTIVE",
  "createdAt": "2026-12-10T09:15:42Z"
}
```

#### `GET /api/reservations`

Reservations of the client from the `client_id` cookie, in the same shape as above, including
cancelled ones. Sorted by `startTime`, latest first.

#### `DELETE /api/reservations/{id}`

Cancels a reservation (the status changes to `CANCELLED`, the row stays). Response `204 No Content`.

- an upcoming or ongoing reservation can be cancelled,
- an already cancelled or already finished reservation cannot (`409`),
- someone else's or a non-existent reservation gives `404`.

### Errors

Every error uses the RFC 9457 format (problem details) with an extra `code` field and,
for validation errors, an `errors` map (field → message):

```json
{
  "title": "Request validation failed",
  "status": 400,
  "detail": "Some fields are invalid.",
  "code": "VALIDATION_FAILED",
  "errors": { "durationHours": "must be between 1 and 6" }
}
```

| `code` | Status | When |
|--------|--------|------|
| `VALIDATION_FAILED` | 400 | invalid fields or parameters |
| `MALFORMED_REQUEST` | 400 | missing body or invalid JSON |
| `RESERVATION_IN_PAST` | 400 | reservation start is in the past |
| `NOT_FOUND` | 404 | endpoint does not exist |
| `CHARGER_NOT_FOUND` | 404 | charger does not exist |
| `RESERVATION_NOT_FOUND` | 404 | reservation does not exist or belongs to someone else |
| `METHOD_NOT_ALLOWED` | 405 | HTTP method not supported |
| `RESERVATION_CONFLICT` | 409 | slot overlaps another active reservation of the same charger |
| `RESERVATION_ALREADY_CANCELLED` | 409 | reservation is already cancelled |
| `RESERVATION_ALREADY_FINISHED` | 409 | reservation has already ended |
| `INTERNAL_ERROR` | 500 | unexpected server error |
| `ENERGY_DATA_UNAVAILABLE` | 503 | Carbon Intensity API is not responding |

## Decisions

### Time

- **All times are stored and sent in UTC.** The time zone matters only when we split time into days.
  This way the backend, the database and the API never mix different zones.
- **Days are counted in `Europe/London`**, because the energy data is for the British grid.
  On clock change days a day has 23 or 25 hours (46 or 50 half-hour intervals). Java's `ZoneId`
  handles this, so day boundaries are never calculated by hand as "start + 24 h".
- **"Now" comes from an injected `Clock`.** Tests can set any date, e.g. a clock change day.

### Energy mix

- **Clean energy is a plain sum** of biomass, nuclear, hydro, wind and solar. The API shares are
  already percentages of the whole mix, so the sum is the clean share. It is not normalised to 100%,
  because the API totals are only off by about 0.1%.
- **A partial day is averaged over the intervals that exist**, not over 48. The forecast ends
  during the day after tomorrow, so dividing by 48 would make that day look worse than it is.
  `intervalCount` tells the frontend how much of the day is covered.
- **Rounding to one decimal place happens only at the end**, so rounding errors do not add up.
- **Fuels are mapped by name, not by position**, because the order in the API response is not fixed.

### Charging window

- **The search range is the next 48 hours from now** (or from the optional `from`), not from
  tomorrow 00:00. The driver usually wants to charge as soon as possible, and starting at midnight
  would skip the rest of today.
- **A window can cross midnight.** The intervals are one continuous timeline; days do not matter here.
- **A window cannot span a gap in the data.** Its average would then describe time we have no data for.
- **On a tie the earliest window wins**, so the driver can charge sooner.
- **Simple double loop instead of a sliding window.** There are at most ~100 intervals and a window
  has at most 12, so speed does not matter and the code is easier to read.

### Carbon Intensity API client

- **Timeouts (5 s connect, 10 s read).** Without them a hanging external API would block our requests.
- **No cache, but a fallback.** Every request asks the API for fresh data, because the forecast
  can change at any time and a cache could show an outdated mix. The last successful response is
  kept in memory and returned only when the API fails, if it covers the requested range.
- **Both features fetch the same range** (today, tomorrow and the day after in London) and cut it
  in memory. This range always contains the next 48 hours, so the fallback saved by the mix view
  also works for the charging window, and the other way round.
- **Otherwise any API failure gives `503 ENERGY_DATA_UNAVAILABLE`**, so the frontend can show
  a clear message instead of a generic server error.

### Errors

- **RFC 9457 problem details with an extra `code` field.** It is a standard format, Spring supports it
  out of the box, and `code` lets the frontend show its own message per error without parsing text.
  Existing codes are never renamed, because the frontend depends on them.
- **Validation errors list every invalid field in `errors`**, so the form can highlight each one.

### Reservations

- **No login, an anonymous client id in a cookie instead.** The backend gives every browser a random
  UUID in the `client_id` cookie, and reservations are linked to it. The task does not require
  accounts, and full authentication would take time needed for required features.
  - **Why a cookie and not a header with an id from localStorage:** the cookie is `HttpOnly`, so
    JavaScript cannot read it and it cannot leak through XSS. The id is created by the server,
    not by the client, and the frontend does not have to manage it.
  - **CSRF:** a cookie is sent automatically, so other sites could try to use it. `SameSite=Lax`
    stops the browser from sending it with cross-site POST/DELETE requests.
  - **`Secure`** is on by default and can be turned off with `CLIENT_COOKIE_SECURE=false` only when
    the app runs over plain HTTP.
  - **Cost:** the id belongs to a browser, not a person. Another device or cleared cookies means
    a new id and no access to old reservations. In production I would add real authentication
    (e.g. Spring Security with OAuth2) and keep the `client_id` column as the user id.
- **Reservation id is a UUID**, not a number, so nobody can guess someone else's reservation id.
- **Cancelling changes the status to `CANCELLED` instead of deleting the row.** The history stays and
  the slot becomes free again. Cost: queries must filter by status.
- **The end of a reservation is exclusive**, so 10:00–12:00 and 12:00–14:00 do not collide.
- **Overlaps are blocked in two places.** The service checks for a conflict first and returns a clear
  `409`. The database also has an exclusion constraint (`ex_reservation_no_overlap`) on active
  reservations of the same charger, so two requests sent at the same moment cannot both succeed.
  When the database rejects the second one, the service turns that error into the same `409`.
  - **Why a constraint and not a row lock** (`SELECT ... FOR UPDATE` on the charger): the rule lives
    in the database, so it holds for every way of writing data, not only for code that remembers to
    take the lock. Cost: it is PostgreSQL-specific (`btree_gist` extension).
- **Someone else's reservation gives `404`, not `403`**, so the API does not reveal that it exists.
- **An ongoing reservation can be cancelled, a finished one cannot.** Cancelling an ongoing one frees
  the rest of the slot for others; a finished one is history, so changing it makes no sense.
  Cancelling twice gives `409` instead of silently succeeding, so the frontend can show what happened.
- **"My reservations" include cancelled ones**, so the user sees the full history with statuses.
- **Five chargers in British cities**, because the energy data covers the British grid.
  The location does not affect calculations: the mix is the same for the whole grid.

### Project structure and hosting

- **Two repositories: backend and frontend.** Each can be built, tested and deployed on its own,
  with its own CI and Docker image. The only link between them is the HTTP API described above.
  Cost: an API change has to be made in both repositories.
- **Packages by feature** (`energy`, `charger`, `reservation`) instead of by layer, so everything
  about one feature is in one place.
- **Calculations in plain classes without Spring** (`EnergyMixCalculator`, `ChargingWindowFinder`,
  `DayRange`), so they are tested with simple unit tests.
- **Database schema only through Flyway migrations**, with `ddl-auto=validate`. Applied migrations
  are never edited; every change is a new migration.
- **PostgreSQL runs in a container on my own VPS**, instead of a managed service like Neon or Supabase,
  which the task gives as examples. A VPS is cloud hosting too, and I already had one:
  - the database, backend and frontend run in one `docker compose` setup, deployed and updated
    the same way;
  - free plans of managed databases have limits and suspend an idle database, so the first request
    after a break is slow; a container on the VPS is always on;
  - the backend reaches the database over the internal Docker network, and the database port is
    not reachable from the internet.

  Cost: backups and updates are my job, not the provider's. The next step would be a daily
  `pg_dump` from cron, copied off the server.
- **No HTTPS: the app is served over plain HTTP on the server's IP and one port (10392).**
  The frontend's nginx serves the static files and forwards `/api` to the backend inside the Docker
  network, so the database and the backend are not reachable from the internet. I skipped a domain
  and certificate to spend the time on the required features. Cost: traffic is not encrypted, so
  the `client_id` cookie runs with `CLIENT_COOKIE_SECURE=false`. The next step would be a free domain
  (e.g. DuckDNS) with Caddy in front of port 10392, which gets a certificate automatically, and
  then turning `Secure` back on.
- **CI builds the Docker image, the server only pulls it.** After the tests pass on `main`,
  GitHub Actions pushes `ghcr.io/dysky2/spyrosoft_backend` (tags `latest` and the commit SHA).
  The VPS runs `docker compose pull && docker compose up -d`, so it never compiles anything and only
  tested code is deployed. The SHA tag makes it easy to roll back to an earlier version.

## Extras

Beyond the task requirements:

- **Booking calendar endpoint** (`GET /api/chargers/{id}/reservations`): booked slots of a charger
  for a date range, with `mine` marking the client's own ones, without revealing who booked the rest.
- **Optional `from` for the charging window**, so a driver can look for a window starting later.
- **Overlap protection in the database** (exclusion constraint), safe for requests sent at the same
  moment, not only a check in the code.
- **CI/CD:** tests on every push, and a Docker image in GHCR after green tests on `main`.
- **Health check** (`/actuator/health`), used by Docker Compose to start the frontend only when
  the backend is ready.
- **Fallback when the Carbon Intensity API fails:** the last successful response is returned
  instead of an error, as long as it covers the requested days.

## Tests

```bash
./mvnw test        # Windows: mvnw.cmd test
```

Docker must be running: integration tests start PostgreSQL 17 in a container (Testcontainers),
so no local database or `.env` is needed.

**What matters most and why:**

1. **Calculations** (daily averages, the charging window, day boundaries in UK time). A mistake
   here gives a wrong answer without any error, so nobody would notice it. That is why they have
   the most cases: windows crossing midnight, gaps in the data, ties, partial days, UK summer time.
2. **Reservation rules** (no start in the past, 1–6 full hours, no overlaps, cancelling).
   They protect the data in the database, and the overlap rule is tested on a real PostgreSQL,
   because it depends on a database constraint.
3. **The HTTP contract** (status codes and the `code` field). The frontend shows messages based on
   `code`, so changing it by accident would break the UI without failing any backend logic.

Simple code without logic (entities, DTOs, configuration) is not tested on its own.

| What | How | Classes |
|------|-----|---------|
| Calculations: daily averages, charging window, day boundaries | plain unit tests | `EnergyMixCalculatorTest`, `ChargingWindowFinderTest`, `DayRangeTest` |
| Business rules with a fixed `Clock` | unit tests with mocked repositories | `EnergyServiceTest`, `ReservationServiceTest` |
| HTTP statuses and error format the frontend relies on | `@WebMvcTest` | `*ControllerTest` |
| External API client (URL format, mapping, failures) | `MockRestServiceServer` | `CarbonIntensityClientTest` |
| Anonymous client cookie | servlet mocks | `ClientIdFilterTest` |
| Migrations, overlap query and exclusion constraint on a real database | `@SpringBootTest` + Testcontainers | `ReservationIntegrationTest`, `SpyroSoftBackendApplicationTests` |

**Why Testcontainers and not H2:** the no-overlap rule is a PostgreSQL exclusion constraint
(`btree_gist`), which H2 does not have. Testing it on H2 would test a different database.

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
| `CLIENT_COOKIE_SECURE` | no | `true` | set to `false` when served over plain HTTP (not localhost) |

Locally the variables can be put in a `.env` file in this folder (it is git-ignored).

```bash
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

The API is on `http://localhost:8080/api`, health check on `/actuator/health`.

With Docker: `docker build -t spyrosoft-backend .` and `docker run --env-file .env -p 8080:8080 spyrosoft-backend`.

On the server the database, backend and frontend run in one Docker Compose project with images
from GHCR. Only the frontend port is public; its nginx forwards `/api` to the backend.

## API

All paths start with `/api`. Times are UTC in ISO-8601 (e.g. `2026-12-10T14:30:00Z`),
percentages are numbers from 0 to 100, rounded to one decimal place.

| Endpoint | Description |
|----------|-------------|
| `GET /energy/mix` | average mix for today, tomorrow and the day after (days in `Europe/London`) |
| `GET /energy/charging-window?hours=&from=` | cleanest window of 1–6 h in the next 48 h; `from` is optional |
| `GET /chargers` | list of chargers |
| `GET /chargers/{id}/reservations?from=&to=` | booked slots of a charger for the calendar (max 31 days) |
| `POST /reservations` | create a reservation |
| `GET /reservations` | my reservations, including cancelled ones |
| `DELETE /reservations/{id}` | cancel my reservation (`204`) |

Examples:

```jsonc
// GET /energy/mix (one of 3 days)
{ "date": "2026-12-10", "cleanEnergyPercent": 58.4, "intervalCount": 48,
  "sources": { "biomass": 7.2, "coal": 0.0, "imports": 12.1, "gas": 24.3, "nuclear": 14.8,
               "other": 0.4, "hydro": 1.6, "solar": 2.1, "wind": 32.7 } }

// GET /energy/charging-window?hours=3
{ "start": "2026-12-11T01:00:00Z", "end": "2026-12-11T04:00:00Z", "cleanEnergyPercent": 71.3 }

// GET /chargers
[{ "id": 1, "code": "LDN-01", "name": "King's Cross Rapid Hub", "location": "1 Pancras Square, London" }]

// GET /chargers/1/reservations?from=...&to=...
[{ "startTime": "2026-12-11T10:00:00Z", "endTime": "2026-12-11T12:30:00Z", "mine": true }]

// POST /reservations  (startTime on :00 or :30, not in the past; durationHours 1–6)
{ "chargerId": 1, "startTime": "2026-12-11T10:30:00Z", "durationHours": 2 }

// 201 Created, also the shape of GET /reservations items
{ "id": "3f2b8c1e-6a4d-4c4e-9a51-2d7f0e8b9c10", "chargerId": 1, "status": "ACTIVE",
  "startTime": "2026-12-11T10:30:00Z", "endTime": "2026-12-11T12:30:00Z",
  "createdAt": "2026-12-10T09:15:42Z" }
```

- `intervalCount` is the number of half-hour intervals behind the averages. The forecast ends during
  the day after tomorrow, so that day has fewer; a day without data has `0` and `cleanEnergyPercent: null`.
- The client is identified by the `client_id` cookie set by the backend on the first request
  (`HttpOnly; SameSite=Lax; Path=/api`). The frontend does nothing with it.

### Errors

Errors use RFC 9457 problem details with an extra `code` field and, for validation, an `errors` map:

```json
{ "title": "Request validation failed", "status": 400, "detail": "Some fields are invalid.",
  "code": "VALIDATION_FAILED", "errors": { "durationHours": "must be between 1 and 6" } }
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

**Time and energy data**

- **UTC everywhere, days counted in `Europe/London`.** The time zone only matters when splitting time
  into days, and `ZoneId` handles 23/25-hour clock change days. "Now" comes from an injected `Clock`,
  so tests can use any date.
- **Clean energy is a plain sum** of biomass, nuclear, hydro, wind and solar (API totals are off
  by only ~0.1%). **A partial day is averaged over the intervals that exist**, not over 48,
  otherwise the day after tomorrow would look worse than it is.
- **The charging window is searched from now to now + 48 h**, can cross midnight, cannot span a gap
  in the data, and on a tie the earliest window wins.
- **No cache for the Carbon Intensity API, but a fallback.** The forecast can change at any time, so
  every request gets fresh data. When the API fails, the last successful response is returned
  if it covers the requested days; otherwise `503`.

**Reservations**

- **No login: an anonymous `client_id` cookie.** Accounts are not required by the task. The cookie
  is `HttpOnly` (safe from XSS) and `SameSite=Lax` (blocks cross-site POST/DELETE).
  Cost: the id belongs to a browser, not a person; real authentication would be the next step.
- **Overlaps are blocked in the service and in the database** (exclusion constraint), so two requests
  sent at the same moment cannot both succeed. Both cases return the same `409`.
- **Cancelling sets the status to `CANCELLED`** instead of deleting the row, so history is kept.
  The end time is exclusive (10–12 and 12–14 do not collide). Reservation ids are UUIDs and someone
  else's reservation gives `404`, so ids cannot be guessed or probed.

**Project and hosting**

- **Two repositories**, each with its own tests, CI and Docker image; the HTTP API is the only link.
- **Packages by feature**, calculations in plain classes without Spring, schema only through Flyway.
- **Errors as RFC 9457 with a `code`**, so the frontend picks its own message without parsing text.
- **Everything runs on my own VPS** (database, backend and frontend in one Docker Compose project)
  instead of Render/Vercel for the app and Neon/Supabase for the database. A VPS is cloud hosting too:
  the whole app is deployed and updated the same way, nothing is put to sleep like on free plans,
  and the database is not reachable from the internet. Cost: backups and updates are my job.
- **No HTTPS.** The app is served over plain HTTP on one port, so the cookie runs without `Secure`.
  I spent the time on the required features; the next step is a domain with Caddy in front.
- **CI builds the image, the server only pulls it**, so only tested code is deployed.

## Extras

- **Booking calendar endpoint** with `mine` marking the client's own slots.
- **Optional `from`** for the charging window, to look for a window starting later.
- **Overlap protection in the database**, safe for parallel requests.
- **Fallback when the Carbon Intensity API fails.**
- **CI/CD** with Docker images in GHCR and a health check used by Docker Compose.

## Tests

```bash
./mvnw test        # Windows: mvnw.cmd test
```

Docker must be running: integration tests start PostgreSQL in a container (Testcontainers).

What I test first: **calculations** (a mistake gives a wrong number without any error),
**reservation rules** (they protect the data) and **the HTTP contract** (the frontend relies on
status codes and `code`). Code without logic (entities, DTOs, configuration) is not tested on its own.

- Unit tests: mix averages, charging window, day boundaries, services with a fixed `Clock`.
- `@WebMvcTest`: statuses and error format of every controller.
- `MockRestServiceServer`: the Carbon Intensity API client, including failures and the fallback.
- Testcontainers: migrations and the overlap constraint on a real PostgreSQL. H2 has no exclusion
  constraints, so it would test a different database.

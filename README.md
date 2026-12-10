# SpyroSoft backend

Backend of a web app for electric car drivers in Great Britain: energy mix forecast,
the cleanest charging window and charger reservations.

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
| `from` | no | earliest start of the window (UTC); defaults to now |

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
  { "id": 1, "code": "LDN-01", "name": "...", "location": "London" }
]
```

#### `GET /api/chargers/{id}/reservations?from={from}&to={to}`

Booked slots of a charger for the calendar view: active reservations only, without information
about who made them. `from` and `to` (UTC) are required.

```json
[
  { "startTime": "2026-12-11T10:00:00Z", "endTime": "2026-12-11T12:30:00Z" }
]
```

### Reservations

Every request requires the `X-Client-Id` header with the client's UUID (the frontend generates it
and keeps it in localStorage). A client sees and cancels only their own reservations.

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

Reservations of the client from the `X-Client-Id` header, in the same shape as above.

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
| `INVALID_CLIENT_ID` | 400 | missing `X-Client-Id` header or it is not a UUID |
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

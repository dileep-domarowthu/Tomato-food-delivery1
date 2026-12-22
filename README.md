# Tomato Live

Order dispatch and live tracking backend. Java 21, Spring Boot 3.5, PostgreSQL 16, Redis 7. A modular monolith.

## Run

    docker compose up --build            # app, PostgreSQL, Redis
    open http://localhost:8080/docs      # Swagger UI
    python3 scripts/simulator.py         # 200 orders, 100 moving riders
    mvn verify                           # unit + Testcontainers tests (needs Docker)

Compose enables `EVAL_ENABLED` for local use. The application default is `false`.

## API

| Method and path | Who |
|---|---|
| POST /api/auth/register, /login; GET /me | public / any |
| POST /api/orders (Idempotency-Key) | customer |
| GET /api/orders, /api/orders/{id} | owner, assigned rider, admin |
| POST /api/orders/{id}/status `{"status":"READY"}` | restaurant, rider, customer (cancel), admin |
| GET /api/orders/{id}/track (SSE) | owning customer, admin |
| POST /api/restaurants/me/menu; GET /api/restaurants/{id}/menu | restaurant / any |
| POST /api/riders/{id}/location `{"latitude","longitude"}` | that rider |
| GET /api/riders/{id}/offers; POST .../offers/{offerId}/accept | that rider |
| POST /api/payments/webhook (X-Signature) | payment provider |
| POST /api/support/ask `{"order_id","question"}` | customer, admin |
| GET /api/admin/overview, /delays | admin |
| POST /api/eval/actors | only when EVAL_ENABLED=true |

Create order: `{"restaurant_id":"REST101","items":[{"menu_item_id":"ITEM104","quantity":1}],"latitude":12.93,"longitude":77.62}`.
Coordinates are optional. In evaluation mode `items` may be omitted and the restaurant's default item (450) is used.

## Status rules

PENDING_PAYMENT -> PLACED (payment webhook only) -> ACCEPTED -> READY -> PICKED_UP -> DELIVERED.
Restaurant and admin can cancel before pickup; customers can cancel before the restaurant accepts.

## SSE

`GET /api/orders/{id}/track` with `Authorization: Bearer`. Events: `snapshot` (on connect and reconnect),
`status`, `location` (`orderId, latitude, longitude, etaMinutes`), `ping` (every 15 s).

## Webhook

`X-Signature: t=<unix>,v1=<hex HMAC-SHA256(secret, "<t>.<raw body>")>`, 300 s tolerance.
Bad or stale signature: 401. Repeated event id: 409. Wrong amount: 422.

## Deploy

Any Docker host with managed PostgreSQL and Redis (6.2 or later). Set the variables in `.env.example`.
`DATABASE_URL` must be in JDBC form (`jdbc:postgresql://host:5432/db`), not `postgres://user:pass@host/db`.
Health check: `/actuator/health`.

## Docs

[Architecture and walkthrough answers](docs/ARCHITECTURE.md), [phases and class guide](docs/CLASS_GUIDE.md), [manual testing](docs/TESTING.md).

## Known limits

ETA is straight-line distance x 1.3 at 25 km/h. Each rider is offered a given order once; if every nearby rider
ignores it, it waits for a new rider. Admin is seeded from ADMIN_EMAIL and ADMIN_PASSWORD.

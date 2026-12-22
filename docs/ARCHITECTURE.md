# Architecture

    HTTP -> controller -> service -> PostgreSQL (truth)
    READY -> outbox row (same transaction) -> relay -> Redis Stream -> DispatchWorker -> offer
    rider ping -> Redis GEO + last-seen -> Redis pub/sub -> SSE subscribers

## Walkthrough answers

**How is double assignment prevented?** Accepting is one transaction that locks the order row, then the rider row,
then the offer (`SELECT ... FOR UPDATE`) and re-checks everything. Behind that, two partial unique indexes allow only
one PENDING offer and one active assignment per order. Example: two people grab the last ticket; the second waits at
the counter and is then told it is gone.

**Capacity?** The rider row is locked while counting `active_orders` plus open offers, so an open offer reserves a slot.
A CHECK constraint (`active_orders <= capacity`) is the backstop. Dispatchers use `SKIP LOCKED` to move past a busy rider.

**Accept after 30 seconds?** `expires_at` is checked inside the accept transaction, so it returns 409 OFFER_EXPIRED
even if the sweeper has not run yet. The sweeper marks it EXPIRED and the retry job offers the next rider.
Delay to the next offer is about 1-2 s.

**Location writes?** A ping is GEOADD + ZADD in Redis, with no PostgreSQL write. 100 riders every 5 s is 20 pings/s;
10,000 riders is 2,000/s. The next step would be pipelining, then one GEO key per zone across a Redis Cluster.

**Duplicate webhooks?** The event id is inserted with ON CONFLICT DO NOTHING in the same transaction as the payment.
A failure rolls both back, so the provider can retry.

**Guaranteed dispatch?** The transactional outbox saves the event with the status change. If the worker dies after
reading a message, the retry job finds READY orders with no rider and no open offer and queues them again.

**AI hallucination?** Ownership is checked first. Tools take no arguments and are bound to that one order, so the model
cannot read another. Answers with no tool call, or claiming a later state, are replaced by a template built from the data.
The status and delay_reason response fields always come from the database, never from the model. The text guard is a
narrow check, not a proof.

**Delay reasons** (budgets in minutes): payment 5, restaurant accept 5, preparation 20, dispatch 3, rider pickup 10,
drive estimate + 10. The stage furthest over budget wins; otherwise UNKNOWN.

## Trade-offs
- Entities use public fields to keep them short; they are never returned by the API (DTOs are).
- SSE events are not replayed; a reconnect gets a fresh snapshot.
- Bonus: rate limiting is on by default; `BATCHING_ENABLED` (same restaurant, drop within 1.5 km) and `SURGE_ENABLED`
  (busiest zone first, wider radius after 60 s) are off by default so "nearest rider first" holds.

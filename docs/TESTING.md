# Manual testing (Postman or curl)

Start with `docker compose up --build`. B=http://localhost:8080

1. `POST $B/api/eval/actors` body `{"riders":2,"restaurants":1,"customers":1,"near":{"lat":12.9352,"lng":77.6245},"rider_capacity":2}`
   -> 200. Copy ids and tokens. Riders go offline after 60 s without a ping.
2. `POST $B/api/riders/{rider}/location` (rider token) `{"latitude":12.9352,"longitude":77.6245}` -> `{"ok":true}`.
   Check: `docker compose exec redis redis-cli GEOPOS riders:geo {rider}` and `ZSCORE riders:seen {rider}`.
3. `POST $B/api/orders` (customer token, header `Idempotency-Key: k1`) `{"restaurant_id":"{restaurant}"}`
   -> 201 `PENDING_PAYMENT`, total 450. Repeat: same id. Different body, same key: 422.
   Tables: orders, order_items, idempotency_keys, order_status_history.
4. Pay (edit ORD id):

       BODY='{"id":"evt_1","type":"payment.succeeded","data":{"order_id":"ORD104","amount":450}}'
       T=$(date +%s); S=$(printf '%s.%s' "$T" "$BODY" | openssl dgst -sha256 -hmac whsec_aiopen_r2_test | sed 's/.* //')
       curl -i $B/api/payments/webhook -H "X-Signature: t=$T,v1=$S" -d "$BODY"

   -> 200 processed; status PLACED; rows in payments and webhook_events. Again: 409. Changed secret: 401.
5. Open tracking: `curl -N $B/api/orders/{order}/track -H "Authorization: Bearer {customer}"`.
6. `POST $B/api/orders/{order}/status` (restaurant token) `{"status":"ACCEPTED"}`, then `{"status":"READY"}`.
   Sending `ACCEPTED` again: 409 ILLEGAL_TRANSITION. Table outbox_events gets published_at.
7. `GET $B/api/riders/{rider}/offers` -> `{"offers":[{"offer_id":"OFFER..","order_id":".."}]}` (check both riders).
8. `POST $B/api/riders/{rider}/offers/{offer}/accept` -> 200. Tables rider_offers, rider_assignments, rider_profiles.
   For a late test wait 30 s first -> 409 OFFER_EXPIRED.
9. Ping again: the stream shows a `location` event. Then, as rider, status `PICKED_UP` and `DELIVERED`.
10. `POST $B/api/support/ask` (customer) `{"order_id":"{order}","question":"Why is my order late?"}` -> real status and delay_reason.

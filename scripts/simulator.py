#!/usr/bin/env python3
"""Load simulator (stdlib only). Server needs EVAL_ENABLED=true.
Usage: python3 scripts/simulator.py --url http://localhost:8080 --orders 200 --riders 100"""
import argparse, hashlib, hmac, json, random, threading, time, urllib.error, urllib.request, uuid
from collections import Counter
from concurrent.futures import ThreadPoolExecutor

p = argparse.ArgumentParser()
p.add_argument("--url", default="http://localhost:8080")
p.add_argument("--orders", type=int, default=200)
p.add_argument("--riders", type=int, default=100)
p.add_argument("--duration", type=int, default=120, help="seconds over which orders are created")
p.add_argument("--secret", default="whsec_aiopen_r2_test")
a = p.parse_args()
CENTER = (12.9352, 77.6245)

def call(method, path, token=None, body=None, headers=None, raw=None):
    data = raw if raw is not None else (json.dumps(body).encode() if body is not None else None)
    h = {"Content-Type": "application/json", **(headers or {})}
    if token:
        h["Authorization"] = "Bearer " + token
    try:
        with urllib.request.urlopen(urllib.request.Request(a.url + path, data, h, method=method), timeout=20) as r:
            return r.status, json.loads(r.read() or b"{}")
    except urllib.error.HTTPError as e:
        return e.code, {}
    except OSError:
        return 0, {}

code, actors = call("POST", "/api/eval/actors", body={"riders": a.riders, "restaurants": 10, "customers": 50,
                    "near": {"lat": CENTER[0], "lng": CENTER[1]}, "rider_capacity": 2})
if code != 200:
    raise SystemExit(f"eval actors failed: HTTP {code}. Is EVAL_ENABLED=true?")

lock = threading.Lock()
winners, ready_at, assigned_at = {}, {}, {}
active, errors = Counter(), Counter()
stats = {"double": 0, "capacity": 0, "delivered": 0}
stop = threading.Event()

def rider_loop(rider):
    rid, token = rider["id"], rider["token"]
    lat = CENTER[0] + random.uniform(-.01, .01)
    lng = CENTER[1] + random.uniform(-.01, .01)
    carried, last_ping = {}, 0
    time.sleep(random.random())
    while not stop.is_set():
        if time.time() - last_ping >= 5:
            lat += random.uniform(-.0005, .0005)
            lng += random.uniform(-.0005, .0005)
            code, _ = call("POST", f"/api/riders/{rid}/location", token, {"latitude": lat, "longitude": lng})
            if code != 200:
                errors[f"location {code}"] += 1
            last_ping = time.time()
        _, res = call("GET", f"/api/riders/{rid}/offers", token)
        for offer in res.get("offers", []):
            code, _ = call("POST", f"/api/riders/{rid}/offers/{offer['offer_id']}/accept", token)
            if code == 200:
                oid = offer["order_id"]
                with lock:
                    if winners.setdefault(oid, rid) != rid:
                        stats["double"] += 1
                    assigned_at.setdefault(oid, time.time())
                    active[rid] += 1
                    if active[rid] > rider["capacity"]:
                        stats["capacity"] += 1
                carried[oid] = time.time()
        for oid, since in list(carried.items()):
            if time.time() - since < 10:
                continue
            call("POST", f"/api/orders/{oid}/status", token, {"status": "PICKED_UP"})
            with lock:
                active[rid] -= 1   # decrement first: the server frees the slot during the next call
            code, _ = call("POST", f"/api/orders/{oid}/status", token, {"status": "DELIVERED"})
            if code == 200:
                del carried[oid]
                with lock:
                    stats["delivered"] += 1
            else:
                with lock:
                    active[rid] += 1
                errors[f"deliver {code}"] += 1
        stop.wait(1)

def create_order(i):
    customer = random.choice(actors["customers"])
    restaurant = random.choice(actors["restaurants"])
    code, order = call("POST", "/api/orders", customer["token"], {"restaurant_id": restaurant["id"]},
                       {"Idempotency-Key": str(uuid.uuid4())})
    if code != 201:
        errors[f"create {code}"] += 1
        return
    body = json.dumps({"id": "evt_" + uuid.uuid4().hex, "type": "payment.succeeded",
                       "data": {"order_id": order["id"], "amount": order["total"]}}).encode()
    t = int(time.time())
    sig = hmac.new(a.secret.encode(), f"{t}.".encode() + body, hashlib.sha256).hexdigest()
    call("POST", "/api/payments/webhook", raw=body, headers={"X-Signature": f"t={t},v1={sig}"})
    call("POST", f"/api/orders/{order['id']}/status", restaurant["token"], {"status": "ACCEPTED"})
    with lock:
        ready_at[order["id"]] = time.time()
    code, _ = call("POST", f"/api/orders/{order['id']}/status", restaurant["token"], {"status": "READY"})
    if code != 200:
        errors[f"ready {code}"] += 1

threads = [threading.Thread(target=rider_loop, args=(r,), daemon=True) for r in actors["riders"]]
for t in threads:
    t.start()
with ThreadPoolExecutor(20) as pool:
    for i in range(a.orders):
        pool.submit(create_order, i)
        time.sleep(a.duration / a.orders)
deadline = time.time() + 90
while time.time() < deadline and len(winners) < len(ready_at):
    time.sleep(1)
stop.set()
for t in threads:
    t.join(timeout=30)

waits = sorted(assigned_at[o] - ready_at[o] for o in assigned_at if o in ready_at)
print(f"orders ready       : {len(ready_at)}")
print(f"orders assigned    : {len(winners)}")
print(f"orders unassigned  : {len(ready_at) - len(winners)}")
print(f"orders delivered   : {stats['delivered']}")
print(f"double assignments : {stats['double']}")
print(f"capacity violations: {stats['capacity']}")
if waits:
    print(f"ready->assigned    : p50 {waits[len(waits) // 2]:.1f}s, p95 {waits[int(len(waits) * .95)]:.1f}s")
print(f"errors             : {dict(errors)}")
raise SystemExit(1 if stats["double"] or stats["capacity"] else 0)

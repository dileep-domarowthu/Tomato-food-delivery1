CREATE SEQUENCE id_seq START 101;

CREATE TABLE users (
  id VARCHAR(32) PRIMARY KEY,
  email VARCHAR(160) NOT NULL UNIQUE,
  password_hash VARCHAR(100) NOT NULL,
  name VARCHAR(120) NOT NULL,
  role VARCHAR(20) NOT NULL CHECK (role IN ('CUSTOMER','RESTAURANT','RIDER','ADMIN')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE customer_profiles (
  user_id VARCHAR(32) PRIMARY KEY REFERENCES users(id),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE restaurant_profiles (
  user_id VARCHAR(32) PRIMARY KEY REFERENCES users(id),
  latitude DOUBLE PRECISION NOT NULL,
  longitude DOUBLE PRECISION NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE rider_profiles (
  user_id VARCHAR(32) PRIMARY KEY REFERENCES users(id),
  capacity INT NOT NULL CHECK (capacity > 0),
  active_orders INT NOT NULL DEFAULT 0 CHECK (active_orders >= 0),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT rider_within_capacity CHECK (active_orders <= capacity)
);
CREATE TABLE restaurant_menu_items (
  id VARCHAR(32) PRIMARY KEY,
  restaurant_id VARCHAR(32) NOT NULL REFERENCES users(id),
  name VARCHAR(120) NOT NULL,
  price NUMERIC(10,2) NOT NULL CHECK (price > 0),
  available BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_menu_restaurant ON restaurant_menu_items(restaurant_id);
CREATE TABLE orders (
  id VARCHAR(32) PRIMARY KEY,
  customer_id VARCHAR(32) NOT NULL REFERENCES users(id),
  restaurant_id VARCHAR(32) NOT NULL REFERENCES users(id),
  rider_id VARCHAR(32) REFERENCES users(id),
  status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING_PAYMENT','PLACED','ACCEPTED','READY','PICKED_UP','DELIVERED','CANCELLED')),
  total NUMERIC(10,2) NOT NULL CHECK (total > 0),
  restaurant_lat DOUBLE PRECISION NOT NULL,
  restaurant_lng DOUBLE PRECISION NOT NULL,
  drop_lat DOUBLE PRECISION NOT NULL,
  drop_lng DOUBLE PRECISION NOT NULL,
  paid_at TIMESTAMPTZ,
  accepted_at TIMESTAMPTZ,
  ready_at TIMESTAMPTZ,
  assigned_at TIMESTAMPTZ,
  picked_up_at TIMESTAMPTZ,
  delivered_at TIMESTAMPTZ,
  next_dispatch_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_orders_customer ON orders(customer_id, created_at DESC);
CREATE INDEX idx_orders_restaurant ON orders(restaurant_id, created_at DESC);
CREATE INDEX idx_orders_waiting ON orders(next_dispatch_at) WHERE status = 'READY' AND rider_id IS NULL;
CREATE TABLE order_items (
  id BIGSERIAL PRIMARY KEY,
  order_id VARCHAR(32) NOT NULL REFERENCES orders(id),
  menu_item_id VARCHAR(32) NOT NULL REFERENCES restaurant_menu_items(id),
  quantity INT NOT NULL CHECK (quantity > 0),
  unit_price NUMERIC(10,2) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_items_order ON order_items(order_id);
CREATE TABLE order_status_history (
  id BIGSERIAL PRIMARY KEY,
  order_id VARCHAR(32) NOT NULL REFERENCES orders(id),
  status VARCHAR(20) NOT NULL,
  actor_id VARCHAR(32),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_history_order ON order_status_history(order_id, id);
CREATE TABLE idempotency_keys (
  customer_id VARCHAR(32) NOT NULL REFERENCES users(id),
  idem_key VARCHAR(128) NOT NULL,
  request_hash VARCHAR(64) NOT NULL,
  order_id VARCHAR(32) REFERENCES orders(id),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (customer_id, idem_key)
);
CREATE TABLE rider_offers (
  id VARCHAR(32) PRIMARY KEY,
  order_id VARCHAR(32) NOT NULL REFERENCES orders(id),
  rider_id VARCHAR(32) NOT NULL REFERENCES users(id),
  status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING','ACCEPTED','EXPIRED','CANCELLED')),
  expires_at TIMESTAMPTZ NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (order_id, rider_id)
);
CREATE UNIQUE INDEX uq_one_pending_offer ON rider_offers(order_id) WHERE status = 'PENDING';
CREATE INDEX idx_offers_rider ON rider_offers(rider_id) WHERE status = 'PENDING';
CREATE INDEX idx_offers_expiry ON rider_offers(expires_at) WHERE status = 'PENDING';
CREATE TABLE rider_assignments (
  id BIGSERIAL PRIMARY KEY,
  order_id VARCHAR(32) NOT NULL REFERENCES orders(id),
  rider_id VARCHAR(32) NOT NULL REFERENCES users(id),
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_one_active_assignment ON rider_assignments(order_id) WHERE active;
CREATE TABLE payments (
  id BIGSERIAL PRIMARY KEY,
  order_id VARCHAR(32) NOT NULL UNIQUE REFERENCES orders(id),
  event_id VARCHAR(100) NOT NULL,
  amount NUMERIC(10,2) NOT NULL CHECK (amount > 0),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE webhook_events (
  id VARCHAR(100) PRIMARY KEY,
  type VARCHAR(60) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE outbox_events (
  id BIGSERIAL PRIMARY KEY,
  order_id VARCHAR(32) NOT NULL REFERENCES orders(id),
  published_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_outbox_unpublished ON outbox_events(id) WHERE published_at IS NULL;

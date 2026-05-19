/*
  # Flower Shop Bot - Full Schema

  ## Overview
  Complete schema for a Telegram flower shop bot with roles, inventory tracking,
  order lifecycle, and discount system.

  ## Tables

  ### roles
  - Predefined roles: client, florist, admin

  ### users
  - telegram_id (was vk_user_id - corrected)
  - Linked to roles via user_roles

  ### user_roles
  - Many-to-many between users and roles

  ### inventory
  - Tracks flower/component stock with min_stock_level

  ### products
  - Bouquets/items for sale
  - status: 'available' | 'unavailable'

  ### product_components
  - Which inventory items and how many are needed per product
  - Enables auto-deduction of stock when order is assembled

  ### discount_tiers
  - Tiered discount table: min_amount -> discount_percent

  ### orders
  - Full order lifecycle: Создан -> Подтверждён/Отменён -> В работе -> Собран -> Ожидает подтверждения клиентом -> Выдан
  - Stores delivery info, total, discount applied

  ### order_items
  - Products + quantities per order

  ## Security
  - This is a SQLite-style schema used via JDBC in a Java bot
  - RLS is not applicable (direct JDBC connection, not PostgREST)
  - Tables designed for correctness and referential integrity
*/

-- Roles table
CREATE TABLE IF NOT EXISTS roles (
  id   SERIAL PRIMARY KEY,
  code TEXT UNIQUE NOT NULL,
  name TEXT NOT NULL
);

INSERT INTO roles (code, name) VALUES
  ('client',   'Клиент'),
  ('florist',  'Флорист'),
  ('admin',    'Администратор')
ON CONFLICT (code) DO NOTHING;

-- Users table (telegram_id replaces vk_user_id)
CREATE TABLE IF NOT EXISTS users (
  id          SERIAL PRIMARY KEY,
  telegram_id BIGINT UNIQUE NOT NULL,
  full_name   TEXT NOT NULL DEFAULT '',
  is_active   BOOLEAN NOT NULL DEFAULT TRUE,
  created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- User roles junction
CREATE TABLE IF NOT EXISTS user_roles (
  user_id INTEGER NOT NULL REFERENCES users(id),
  role_id INTEGER NOT NULL REFERENCES roles(id),
  PRIMARY KEY (user_id, role_id)
);

-- Inventory: flowers and materials
CREATE TABLE IF NOT EXISTS inventory (
  id                 SERIAL PRIMARY KEY,
  item_name          TEXT NOT NULL,
  quantity_available NUMERIC(10,2) NOT NULL DEFAULT 0,
  min_stock_level    NUMERIC(10,2) NOT NULL DEFAULT 10,
  unit               TEXT NOT NULL DEFAULT 'шт'
);

-- Products catalog
CREATE TABLE IF NOT EXISTS products (
  id          SERIAL PRIMARY KEY,
  name        TEXT NOT NULL,
  description TEXT NOT NULL DEFAULT '',
  price       NUMERIC(10,2) NOT NULL,
  is_active   BOOLEAN NOT NULL DEFAULT TRUE,
  status      TEXT NOT NULL DEFAULT 'available'
);

-- Product components: which inventory items make up a product
CREATE TABLE IF NOT EXISTS product_components (
  id             SERIAL PRIMARY KEY,
  product_id     INTEGER NOT NULL REFERENCES products(id),
  inventory_id   INTEGER NOT NULL REFERENCES inventory(id),
  quantity_needed NUMERIC(10,2) NOT NULL DEFAULT 1
);

-- Discount tiers: order total >= min_amount gets discount_percent off
CREATE TABLE IF NOT EXISTS discount_tiers (
  id               SERIAL PRIMARY KEY,
  min_amount       NUMERIC(10,2) NOT NULL,
  discount_percent NUMERIC(5,2)  NOT NULL
);

INSERT INTO discount_tiers (min_amount, discount_percent) VALUES
  (1000,  3),
  (3000,  5),
  (5000,  8),
  (10000, 12)
ON CONFLICT DO NOTHING;

-- Orders
CREATE TABLE IF NOT EXISTS orders (
  id              SERIAL PRIMARY KEY,
  user_id         INTEGER NOT NULL REFERENCES users(id),
  status          TEXT NOT NULL DEFAULT 'Создан',
  delivery_type   TEXT NOT NULL DEFAULT 'Самовывоз',
  address         TEXT NOT NULL DEFAULT '',
  scheduled_at    TEXT NOT NULL DEFAULT '',
  total_amount    NUMERIC(10,2) NOT NULL DEFAULT 0,
  discount_percent NUMERIC(5,2) NOT NULL DEFAULT 0,
  final_amount    NUMERIC(10,2) NOT NULL DEFAULT 0,
  florist_id      INTEGER REFERENCES users(id),
  bouquet_photo   TEXT,
  created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Order items
CREATE TABLE IF NOT EXISTS order_items (
  id         SERIAL PRIMARY KEY,
  order_id   INTEGER NOT NULL REFERENCES orders(id),
  product_id INTEGER NOT NULL REFERENCES products(id),
  quantity   INTEGER NOT NULL DEFAULT 1,
  unit_price NUMERIC(10,2) NOT NULL DEFAULT 0
);

-- Reviews
CREATE TABLE IF NOT EXISTS reviews (
  id         SERIAL PRIMARY KEY,
  order_id   INTEGER NOT NULL REFERENCES orders(id),
  user_id    INTEGER NOT NULL REFERENCES users(id),
  text       TEXT NOT NULL DEFAULT '',
  rating     INTEGER NOT NULL DEFAULT 5,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Seed: some sample inventory
INSERT INTO inventory (item_name, quantity_available, min_stock_level, unit) VALUES
  ('Роза красная',    50, 10, 'шт'),
  ('Роза белая',      40, 10, 'шт'),
  ('Тюльпан',         60, 15, 'шт'),
  ('Хризантема',      30, 10, 'шт'),
  ('Гипсофила',       20,  5, 'шт'),
  ('Упаковочная лента', 100, 20, 'шт')
ON CONFLICT DO NOTHING;

-- Seed: sample products
INSERT INTO products (name, description, price, is_active, status) VALUES
  ('Букет "Классика"',     '5 красных роз с гипсофилой',           800,  TRUE, 'available'),
  ('Букет "Нежность"',     '7 белых роз с упаковкой',              1200, TRUE, 'available'),
  ('Букет "Весна"',        '10 тюльпанов в крафтовой упаковке',    1500, TRUE, 'available'),
  ('Букет "Роскошь"',      '15 красных роз премиум',               3500, TRUE, 'available'),
  ('Композиция "Сад"',     'Хризантемы, розы, зелень',             2200, TRUE, 'available')
ON CONFLICT DO NOTHING;

-- Seed: product components (which flowers go into each bouquet)
INSERT INTO product_components (product_id, inventory_id, quantity_needed) VALUES
  (1, 1, 5),  -- "Классика": 5 красных роз
  (1, 5, 2),  -- "Классика": 2 гипсофилы
  (2, 2, 7),  -- "Нежность": 7 белых роз
  (2, 6, 1),  -- "Нежность": 1 упаковочная лента
  (3, 3, 10), -- "Весна": 10 тюльпанов
  (3, 6, 1),  -- "Весна": 1 упаковочная лента
  (4, 1, 15), -- "Роскошь": 15 красных роз
  (4, 6, 1),  -- "Роскошь": 1 упаковочная лента
  (5, 4, 5),  -- "Сад": 5 хризантем
  (5, 1, 3),  -- "Сад": 3 красных розы
  (5, 5, 3)   -- "Сад": 3 гипсофилы
ON CONFLICT DO NOTHING;

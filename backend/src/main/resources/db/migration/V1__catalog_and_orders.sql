CREATE TABLE product (
    sku text PRIMARY KEY,
    name text NOT NULL,
    category text NOT NULL,
    description text NOT NULL,
    image text NOT NULL,
    price_cents integer NOT NULL CHECK (price_cents BETWEEN 1 AND 10000000),
    stock integer NOT NULL CHECK (stock >= 0),
    display_order integer NOT NULL
);

CREATE TABLE shop_order (
    id uuid PRIMARY KEY,
    idempotency_key uuid NOT NULL UNIQUE,
    request_fingerprint text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE order_line (
    order_id uuid NOT NULL REFERENCES shop_order(id),
    sku text NOT NULL REFERENCES product(sku),
    name_snapshot text NOT NULL,
    price_cents integer NOT NULL CHECK (price_cents > 0),
    quantity integer NOT NULL CHECK (quantity BETWEEN 1 AND 10),
    PRIMARY KEY (order_id, sku)
);

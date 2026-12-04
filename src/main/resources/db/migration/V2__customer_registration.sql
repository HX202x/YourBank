CREATE TABLE demo_customer (
    username varchar(20) PRIMARY KEY,
    password_hash varchar(100) NOT NULL
);

ALTER TABLE payment_order
    ADD COLUMN customer varchar(20) NOT NULL DEFAULT 'mara.klein',
    DROP CONSTRAINT payment_order_request_key_key,
    ADD UNIQUE (customer, request_key);
CREATE INDEX payment_customer_date_idx ON payment_order (customer, created_at DESC);

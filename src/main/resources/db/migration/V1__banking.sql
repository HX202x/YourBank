CREATE TABLE bank_account (
    id varchar(30) PRIMARY KEY,
    label varchar(60) NOT NULL,
    balance bigint NOT NULL CHECK (balance >= 0)
);

CREATE TABLE payment_order (
    id uuid PRIMARY KEY,
    request_key uuid NOT NULL UNIQUE,
    source_account varchar(30) NOT NULL REFERENCES bank_account(id),
    target_account varchar(30) REFERENCES bank_account(id),
    recipient varchar(100) NOT NULL,
    iban varchar(22) NOT NULL,
    reference varchar(140) NOT NULL,
    cents bigint NOT NULL CHECK (cents > 0),
    payee_result varchar(30) NOT NULL,
    status varchar(30) NOT NULL CHECK (status IN ('PENDING','BOOKED','REJECTED','EXPIRED')),
    created_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    booked_at timestamptz
);

CREATE TABLE booking (
    id uuid PRIMARY KEY,
    payment_id uuid REFERENCES payment_order(id),
    account_id varchar(30) NOT NULL REFERENCES bank_account(id),
    description varchar(100) NOT NULL,
    reference varchar(140) NOT NULL,
    cents bigint NOT NULL,
    booked_at timestamptz NOT NULL,
    UNIQUE (payment_id, account_id)
);
CREATE INDEX booking_account_date_idx ON booking (account_id, booked_at DESC);
CREATE INDEX payment_status_expiry_idx ON payment_order (status, expires_at);
CREATE INDEX payment_booked_source_idx ON payment_order (source_account, booked_at) WHERE status = 'BOOKED';

CREATE TABLE payment_outbox (
    id uuid PRIMARY KEY,
    payload text NOT NULL,
    created_at timestamptz NOT NULL,
    published_at timestamptz
);

INSERT INTO bank_account VALUES ('giro','Girokonto',410750), ('savings','Tagesgeld',780000);
INSERT INTO booking VALUES
 ('00000000-0000-0000-0000-000000000001',NULL,'giro','Nordlicht Studio','Gehalt',325000,now()-interval '10 hours'),
 ('00000000-0000-0000-0000-000000000002',NULL,'giro','Lindenmarkt','Kartenzahlung',-6450,now()-interval '1 day'),
 ('00000000-0000-0000-0000-000000000003',NULL,'giro','Stadtwerke Berlin','SEPA-Lastschrift',-8900,now()-interval '2 days'),
 ('00000000-0000-0000-0000-000000000004',NULL,'giro','Wohnraum Berlin','Miete',-82000,now()-interval '3 days'),
 ('00000000-0000-0000-0000-000000000005',NULL,'giro','Startguthaben','',183100,now()-interval '5 days'),
 ('00000000-0000-0000-0000-000000000006',NULL,'savings','Startguthaben','',780000,now()-interval '8 days');

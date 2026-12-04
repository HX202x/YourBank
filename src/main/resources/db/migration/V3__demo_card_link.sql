ALTER TABLE demo_customer
    ADD COLUMN linked_card varchar(16)
        CHECK (linked_card IN ('girocard', 'debit'));

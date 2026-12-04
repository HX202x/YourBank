package de.yourbank;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "bank_account")
class Account {
    @Id String id;
    String label;
    long balance;

    protected Account() {}
}

@Entity
@Table(name = "payment_order")
class Payment {
    @Id @GeneratedValue UUID id;
    String customer;
    UUID requestKey;
    String sourceAccount;
    String targetAccount;
    String recipient;
    String iban;
    String reference;
    long cents;
    @Enumerated(EnumType.STRING) PayeeResult payeeResult;
    @Enumerated(EnumType.STRING) PaymentStatus status;
    Instant createdAt;
    Instant expiresAt;
    Instant bookedAt;

    protected Payment() {}
}

enum PayeeResult { MATCH, CLOSE_MATCH, NO_MATCH, UNAVAILABLE, INTERNAL }
enum PaymentStatus { PENDING, BOOKED, REJECTED, EXPIRED }

@Entity
@Table(name = "booking")
class Booking {
    @Id @GeneratedValue UUID id;
    UUID paymentId;
    String accountId;
    String description;
    String reference;
    long cents;
    Instant bookedAt;

    protected Booking() {}

    Booking(Payment payment, String account, String description, long cents) {
        this.paymentId = payment.id;
        this.accountId = account;
        this.description = description;
        this.reference = payment.reference;
        this.cents = cents;
        this.bookedAt = payment.bookedAt;
    }
}

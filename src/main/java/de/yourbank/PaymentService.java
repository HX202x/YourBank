package de.yourbank;

import static de.yourbank.DemoCustomers.accountId;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class PaymentService {
    static final long DAILY_LIMIT = 250000;
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final Set<String> ACCOUNT_IDS = Set.of("giro", "savings");
    private final Accounts accounts;
    private final Payments payments;
    private final Bookings bookings;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final ApplicationEventPublisher events;

    PaymentService(Accounts accounts, Payments payments, Bookings bookings, JdbcTemplate jdbc, ObjectMapper json,
                   ApplicationEventPublisher events) {
        this.accounts = accounts;
        this.payments = payments;
        this.bookings = bookings;
        this.jdbc = jdbc;
        this.json = json;
        this.events = events;
    }

    record Draft(UUID requestKey, String from, String to, String recipient, String iban,
                 String reference, long cents, boolean acknowledged) {}
    record Verification(String result, String suggestedName) {}
    record PaymentView(UUID id, String from, String to, String recipient, String iban, String reference,
                       long cents, String payeeResult, String status, Instant createdAt, Instant expiresAt) {}
    record AccountView(String id, String label, long balance) {}
    record BookingView(UUID id, UUID paymentId, String description, String reference, long cents, Instant bookedAt) {}
    record Dashboard(List<AccountView> accounts, long remainingLimit) {}
    record BookedEvent(UUID eventId, UUID paymentId, String sourceAccount, String targetAccount, long cents, Instant bookedAt) {}

    Verification verify(String iban, String name) {
        var result = PaymentRules.verify(PaymentRules.germanIban(iban), PaymentRules.text(name, 2, 100, "Empfänger"));
        return new Verification(result.name(), result == PayeeResult.CLOSE_MATCH ? "Lina Becker" : null);
    }

    @Transactional(readOnly = true)
    Dashboard dashboard(String customer) {
        return new Dashboard(List.of("giro", "savings").stream().map(id -> {
            Account account = accounts.findById(accountId(customer, id)).orElseThrow();
            return new AccountView(id, account.label, account.balance);
        }).toList(), remaining(customer, Instant.now()));
    }

    @Transactional(readOnly = true)
    List<BookingView> history(String customer, String id) {
        requireAccount(id);
        return bookings.findTop200ByAccountIdOrderByBookedAtDescIdDesc(accountId(customer, id)).stream()
            .map(item -> new BookingView(item.id, item.paymentId, item.description, item.reference, item.cents, item.bookedAt))
            .toList();
    }

    @Transactional(readOnly = true)
    List<PaymentView> orders(String customer, boolean device) {
        Instant now = Instant.now();
        var rows = device ? payments.findTop50ByCustomerAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(customer, PaymentStatus.PENDING, now)
            : payments.findTop50ByCustomerOrderByCreatedAtDesc(customer);
        return rows.stream().map(row -> view(row, now)).toList();
    }

    @Transactional
    PaymentView prepare(String customer, Draft draft) {
        requireAccount(draft.from);
        if (draft.requestKey == null || draft.cents <= 0 || draft.cents > 100_000_000) {
            throw new BankException("Bitte geben Sie einen gültigen Betrag und Auftragsschlüssel ein.");
        }
        String reference = PaymentRules.text(draft.reference, 0, 140, "Verwendungszweck");
        String target = draft.to == null || draft.to.isBlank() ? null : draft.to;
        String recipient;
        String iban = "";
        PayeeResult result;
        if (target == null) {
            if (!"giro".equals(draft.from)) throw new BankException("SEPA-Aufträge sind nur vom Girokonto möglich.");
            recipient = PaymentRules.text(draft.recipient, 2, 100, "Empfänger");
            iban = PaymentRules.germanIban(draft.iban);
            result = PaymentRules.verify(iban, recipient);
        } else {
            requireAccount(target);
            if (target.equals(draft.from)) throw new BankException("Bitte wählen Sie zwei unterschiedliche Konten.");
            recipient = target.equals("giro") ? "Girokonto" : "Tagesgeld";
            result = PayeeResult.INTERNAL;
        }

        String sourceAccount = accountId(customer, draft.from);
        String targetAccount = accountId(customer, target);
        // All drafts for this customer take the same locks before checking the idempotency key.
        var locked = accounts.lockInOrder(List.of(accountId(customer, "giro"), accountId(customer, "savings")));
        Instant now = Instant.now();
        var existing = payments.findByCustomerAndRequestKey(customer, draft.requestKey);
        if (existing.isPresent()) {
            Payment payment = existing.get();
            if (!payment.sourceAccount.equals(sourceAccount) || !Objects.equals(payment.targetAccount, targetAccount)
                    || !payment.recipient.equals(recipient) || !payment.iban.equals(iban)
                    || !payment.reference.equals(reference) || payment.cents != draft.cents) {
                throw new BankException("Dieser Auftragsschlüssel gehört bereits zu einem anderen Auftrag.");
            }
            return view(payment, now);
        }
        if (result != PayeeResult.MATCH && result != PayeeResult.INTERNAL && !draft.acknowledged) {
            throw new BankException("Bitte prüfen und bestätigen Sie den Hinweis zur Empfängerüberprüfung.");
        }
        checkFunds(locked, customer, sourceAccount, targetAccount, draft.cents, now);
        Payment payment = new Payment();
        payment.customer = customer;
        payment.requestKey = draft.requestKey;
        payment.sourceAccount = sourceAccount;
        payment.targetAccount = targetAccount;
        payment.recipient = recipient;
        payment.iban = iban;
        payment.reference = reference;
        payment.cents = draft.cents;
        payment.payeeResult = result;
        payment.status = PaymentStatus.PENDING;
        payment.createdAt = now;
        payment.expiresAt = now.plusSeconds(180);
        Payment saved = payments.save(payment);
        events.publishEvent(new ApprovalNotifications.OrderReady(customer));
        return view(saved, now);
    }

    @Transactional
    PaymentView decide(String customer, UUID id, boolean approved) {
        Payment payment = payments.lockById(id, customer).orElseThrow(() -> new BankException("Auftrag nicht gefunden."));
        if (payment.status != PaymentStatus.PENDING) return view(payment, Instant.now());
        if (!approved) {
            payment.status = payment.expiresAt.isAfter(Instant.now()) ? PaymentStatus.REJECTED : PaymentStatus.EXPIRED;
            return view(payment, Instant.now());
        }
        List<Account> locked = accounts.lockInOrder(payment.targetAccount == null
            ? List.of(payment.sourceAccount) : List.of(payment.sourceAccount, payment.targetAccount));
        Instant now = Instant.now();
        if (!payment.expiresAt.isAfter(now)) {
            payment.status = PaymentStatus.EXPIRED;
            return view(payment, now);
        }
        checkFunds(locked, customer, payment.sourceAccount, payment.targetAccount, payment.cents, now);
        payment.status = PaymentStatus.BOOKED;
        payment.bookedAt = now;
        select(locked, payment.sourceAccount).balance -= payment.cents;
        bookings.save(new Booking(payment, payment.sourceAccount, payment.recipient, -payment.cents));
        if (payment.targetAccount != null) {
            select(locked, payment.targetAccount).balance += payment.cents;
            bookings.save(new Booking(payment, payment.targetAccount, "Umbuchung", payment.cents));
        }
        BookedEvent event = new BookedEvent(UUID.randomUUID(), payment.id, payment.sourceAccount,
            payment.targetAccount, payment.cents, now);
        jdbc.update("INSERT INTO payment_outbox (id, payload, created_at) VALUES (?, ?, ?)",
            event.eventId(), serialize(event), java.sql.Timestamp.from(now));
        return view(payment, now);
    }

    private String serialize(BookedEvent event) {
        try {
            return json.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Zahlungsereignis konnte nicht serialisiert werden.", e);
        }
    }

    private void checkFunds(List<Account> locked, String customer, String source, String target, long cents, Instant now) {
        if (cents > select(locked, source).balance) throw new BankException("Das Guthaben reicht nicht aus.");
        if (target == null && cents > remaining(customer, now)) throw new BankException("Das verfügbare Tageslimit reicht nicht aus.");
    }

    private long remaining(String customer, Instant now) {
        var midnight = LocalDate.ofInstant(now, BERLIN).atStartOfDay(BERLIN).toInstant();
        return Math.max(0, DAILY_LIMIT - payments.dailyExternalTotal(accountId(customer, "giro"), midnight));
    }

    private static Account select(List<Account> locked, String id) {
        return locked.stream().filter(account -> account.id.equals(id)).findFirst()
            .orElseThrow(() -> new BankException("Konto nicht gefunden."));
    }

    private static void requireAccount(String id) {
        if (id == null || !ACCOUNT_IDS.contains(id)) throw new BankException("Unbekanntes Konto.");
    }

    private static PaymentView view(Payment payment, Instant now) {
        PaymentStatus status = payment.status == PaymentStatus.PENDING && !payment.expiresAt.isAfter(now)
            ? PaymentStatus.EXPIRED : payment.status;
        return new PaymentView(payment.id, localAccountId(payment.sourceAccount), localAccountId(payment.targetAccount), payment.recipient, payment.iban,
            payment.reference, payment.cents, payment.payeeResult.name(), status.name(), payment.createdAt, payment.expiresAt);
    }

    private static String localAccountId(String id) {
        return id == null ? null : id.substring(id.indexOf(':') + 1);
    }
}

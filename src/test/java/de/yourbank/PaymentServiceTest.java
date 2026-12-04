package de.yourbank;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;

class PaymentServiceTest {
    private final Accounts accounts = mock(Accounts.class);
    private final Payments payments = mock(Payments.class);
    private final Bookings bookings = mock(Bookings.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final PaymentService service = new PaymentService(accounts, payments, bookings, jdbc,
        new ObjectMapper(), mock(ApplicationEventPublisher.class));

    @Test
    void repeatedApprovalDoesNotRebook() {
        Payment payment = payment(PaymentStatus.BOOKED);
        when(payments.lockById(payment.id, DemoCustomers.DEMO)).thenReturn(Optional.of(payment));

        assertEquals("BOOKED", service.decide(DemoCustomers.DEMO, payment.id, true).status());
        verifyNoInteractions(accounts, bookings, jdbc);
    }

    @Test
    void expiredOrderCannotDebitAccount() {
        Payment payment = payment(PaymentStatus.PENDING);
        payment.expiresAt = Instant.now().minusSeconds(1);
        when(payments.lockById(payment.id, DemoCustomers.DEMO)).thenReturn(Optional.of(payment));
        when(accounts.lockInOrder(List.of("giro"))).thenReturn(List.of());

        assertEquals("EXPIRED", service.decide(DemoCustomers.DEMO, payment.id, true).status());
        verifyNoInteractions(bookings, jdbc);
    }

    @Test
    void rechecksBalanceWhenTheDeviceApproves() {
        Payment payment = payment(PaymentStatus.PENDING);
        when(payments.lockById(payment.id, DemoCustomers.DEMO)).thenReturn(Optional.of(payment));
        Account account = new Account();
        account.id = "giro";
        account.balance = 1999;
        when(accounts.lockInOrder(List.of("giro"))).thenReturn(List.of(account));

        assertThrows(BankException.class, () -> service.decide(DemoCustomers.DEMO, payment.id, true));
        assertEquals(1999L, account.balance);
        verifyNoInteractions(bookings, jdbc);
    }

    private static Payment payment(PaymentStatus status) {
        Payment payment = new Payment();
        payment.id = UUID.randomUUID();
        payment.sourceAccount = "giro";
        payment.payeeResult = PayeeResult.MATCH;
        payment.status = status;
        payment.cents = 2000;
        payment.expiresAt = Instant.now().plusSeconds(120);
        return payment;
    }
}

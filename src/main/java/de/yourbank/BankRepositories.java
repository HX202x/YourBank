package de.yourbank;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface Accounts extends JpaRepository<Account, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id in :ids order by a.id")
    List<Account> lockInOrder(@Param("ids") Collection<String> ids);
}

interface Payments extends JpaRepository<Payment, UUID> {
    Optional<Payment> findByCustomerAndRequestKey(String customer, UUID requestKey);
    List<Payment> findTop50ByCustomerOrderByCreatedAtDesc(String customer);
    List<Payment> findTop50ByCustomerAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(String customer, PaymentStatus status, Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id and p.customer = :customer")
    Optional<Payment> lockById(@Param("id") UUID id, @Param("customer") String customer);

    @Query(value = """
        SELECT COALESCE(SUM(cents), 0) FROM payment_order
        WHERE status = 'BOOKED' AND source_account = :giro AND target_account IS NULL AND booked_at >= :since
        """, nativeQuery = true)
    long dailyExternalTotal(@Param("giro") String giro, @Param("since") Instant since);
}

interface Bookings extends JpaRepository<Booking, UUID> {
    List<Booking> findTop200ByAccountIdOrderByBookedAtDescIdDesc(String accountId);
}

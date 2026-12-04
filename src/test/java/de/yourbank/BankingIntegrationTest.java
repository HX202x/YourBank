package de.yourbank;

import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(properties = "yourbank.kafka-enabled=false")
@Testcontainers
class BankingIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void containers(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @Autowired PaymentService payments;
    @Autowired JdbcTemplate jdbc;

    @Test
    void concurrentApprovalsPostExactlyOnePairAndOneOutboxEvent() throws Exception {
        long giro = balance("giro");
        long savings = balance("savings");
        var draft = new PaymentService.Draft(UUID.randomUUID(), "giro", "savings", null, null, "Reserve", 1500, false);
        var order = payments.prepare(DemoCustomers.DEMO, draft);
        assertEquals(order.id(), payments.prepare(DemoCustomers.DEMO, draft).id());
        assertEquals(giro, balance("giro"));

        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> payments.decide(DemoCustomers.DEMO, order.id(), true));
            var second = executor.submit(() -> payments.decide(DemoCustomers.DEMO, order.id(), true));
            assertEquals("BOOKED", first.get(10, TimeUnit.SECONDS).status());
            assertEquals("BOOKED", second.get(10, TimeUnit.SECONDS).status());
        } finally {
            executor.shutdownNow();
        }

        assertEquals(giro - 1500, balance("giro"));
        assertEquals(savings + 1500, balance("savings"));
        assertEquals(2L, jdbc.queryForObject("SELECT count(*) FROM booking WHERE payment_id = ?",
            Long.class, order.id()));
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM payment_outbox WHERE payload::jsonb ->> 'paymentId' = ?",
            Long.class, order.id().toString()));
    }

    private long balance(String account) {
        return jdbc.queryForObject("SELECT balance FROM bank_account WHERE id = ?", Long.class, account);
    }
}

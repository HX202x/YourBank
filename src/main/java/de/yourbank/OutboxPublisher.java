package de.yourbank;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.NewTopic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "yourbank.kafka-enabled", havingValue = "true")
class OutboxPublisher {
    private static final Logger LOG = LoggerFactory.getLogger(OutboxPublisher.class);
    private static final String TOPIC = "yourbank.payment.booked.v1";
    private final JdbcTemplate jdbc;
    private final KafkaTemplate<String, String> kafka;

    OutboxPublisher(JdbcTemplate jdbc, KafkaTemplate<String, String> kafka) {
        this.jdbc = jdbc;
        this.kafka = kafka;
    }

    @Bean
    NewTopic bookedTopic() {
        return TopicBuilder.name(TOPIC).partitions(1).replicas(1).build();
    }

    @Transactional
    @Scheduled(fixedDelay = 3000)
    public void publish() {
        var events = jdbc.query("""
            SELECT id, payload FROM payment_outbox WHERE published_at IS NULL
            ORDER BY created_at, id LIMIT 20 FOR UPDATE SKIP LOCKED
            """, (row, index) -> new Event(row.getObject("id", UUID.class), row.getString("payload")));
        for (Event event : events) {
            try {
                kafka.send(TOPIC, event.id().toString(), event.payload()).get(9, TimeUnit.SECONDS);
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                return;
            } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException | RuntimeException error) {
                LOG.warn("Kafka-Ereignis {} wird erneut versucht.", event.id(), error);
                return;
            }
            jdbc.update("UPDATE payment_outbox SET published_at = now() WHERE id = ?", event.id());
        }
    }

    private record Event(UUID id, String payload) {}
}

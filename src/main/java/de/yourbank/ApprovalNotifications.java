package de.yourbank;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
class ApprovalNotifications {
    record OrderReady(String customer) {}
    private record Connection(String customer, SseEmitter emitter) {}

    private final Set<Connection> connections = ConcurrentHashMap.newKeySet();

    SseEmitter subscribe(String customer) {
        SseEmitter emitter = new SseEmitter(50_000L);
        Connection connection = new Connection(customer, emitter);
        connections.add(connection);
        emitter.onCompletion(() -> connections.remove(connection));
        emitter.onTimeout(() -> {
            connections.remove(connection);
            emitter.complete();
        });
        emitter.onError(error -> connections.remove(connection));
        send(connection);
        return emitter;
    }

    @TransactionalEventListener
    void notifyDevice(OrderReady event) {
        connections.stream().filter(connection -> connection.customer().equals(event.customer())).forEach(this::send);
    }

    private void send(Connection connection) {
        try {
            connection.emitter().send(SseEmitter.event().name("order").data("refresh"));
        } catch (IOException | IllegalStateException error) {
            connections.remove(connection);
        }
    }
}

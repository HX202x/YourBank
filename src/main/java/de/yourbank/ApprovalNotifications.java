package de.yourbank;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
class ApprovalNotifications {
    record OrderReady() {}

    private final Set<SseEmitter> connections = ConcurrentHashMap.newKeySet();

    SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(50_000L);
        connections.add(emitter);
        emitter.onCompletion(() -> connections.remove(emitter));
        emitter.onTimeout(() -> {
            connections.remove(emitter);
            emitter.complete();
        });
        emitter.onError(error -> connections.remove(emitter));
        send(emitter);
        return emitter;
    }

    @TransactionalEventListener
    void notifyDevice(OrderReady event) {
        connections.forEach(this::send);
    }

    private void send(SseEmitter emitter) {
        try {
            emitter.send(SseEmitter.event().name("order").data("refresh"));
        } catch (IOException | IllegalStateException error) {
            connections.remove(emitter);
        }
    }
}

package de.yourbank;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api")
class BankApi {
    private final PaymentService payments;
    private final ApprovalNotifications notifications;

    BankApi(PaymentService payments, ApprovalNotifications notifications) {
        this.payments = payments;
        this.notifications = notifications;
    }

    record SessionView(String role, String csrfHeader, String csrfToken) {}
    record PayeeRequest(String iban, String recipient) {}
    record Decision(Boolean approved) {}

    @GetMapping("/session")
    SessionView session(Authentication authentication, CsrfToken csrf) {
        String role = null;
        if (authentication != null && !(authentication instanceof AnonymousAuthenticationToken)) {
            role = authentication.getAuthorities().iterator().next().getAuthority().replace("ROLE_", "");
        }
        return new SessionView(role, csrf.getHeaderName(), csrf.getToken());
    }

    @GetMapping("/banking/dashboard")
    PaymentService.Dashboard dashboard() {
        return payments.dashboard();
    }

    @GetMapping("/banking/accounts/{id}/transactions")
    List<PaymentService.BookingView> transactions(@PathVariable String id) {
        return payments.history(id);
    }

    @GetMapping(value = "/banking/accounts/{id}/export", produces = "text/csv")
    ResponseEntity<String> export(@PathVariable String id) {
        var csv = new StringBuilder("\ufeffBuchungszeit;Empfänger / Auftraggeber;Verwendungszweck;Betrag (EUR)\r\n");
        for (var item : payments.history(id)) {
            csv.append(item.bookedAt().atZone(java.time.ZoneId.of("Europe/Berlin")).toOffsetDateTime()).append(';')
                .append(cell(item.description())).append(';').append(cell(item.reference())).append(';')
                .append(BigDecimal.valueOf(item.cents(), 2).toPlainString().replace('.', ',')).append("\r\n");
        }
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=YourBank-" + id + ".csv")
            .header(HttpHeaders.CONTENT_TYPE, "text/csv; charset=UTF-8").body(csv.toString());
    }

    @PostMapping("/banking/payee-check")
    PaymentService.Verification verify(@RequestBody PayeeRequest request) {
        return payments.verify(request.iban(), request.recipient());
    }

    @PostMapping("/banking/orders")
    PaymentService.PaymentView prepare(@RequestBody PaymentService.Draft draft) {
        return payments.prepare(draft);
    }

    @GetMapping("/banking/orders")
    List<PaymentService.PaymentView> orders() {
        return payments.orders(false);
    }

    @GetMapping("/device/orders")
    List<PaymentService.PaymentView> approvals() {
        return payments.orders(true);
    }

    @GetMapping(value = "/device/events", produces = "text/event-stream")
    SseEmitter deviceEvents() {
        return notifications.subscribe();
    }

    @PostMapping("/device/orders/{id}/decision")
    PaymentService.PaymentView decide(@PathVariable UUID id, @RequestBody Decision request) {
        if (request.approved() == null) throw new BankException("Bitte wählen Sie eine Entscheidung.");
        return payments.decide(id, request.approved());
    }

    @ExceptionHandler(BankException.class)
    ResponseEntity<Map<String, String>> invalid(BankException error) {
        return ResponseEntity.badRequest().body(Map.of("message", error.getMessage()));
    }

    private static String cell(String value) {
        String trimmed = value.stripLeading();
        if (!trimmed.isEmpty() && "=+-@".indexOf(trimmed.charAt(0)) >= 0) value = "'" + value;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}

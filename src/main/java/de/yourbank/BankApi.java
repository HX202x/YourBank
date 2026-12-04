package de.yourbank;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class BankApi {
    private final PaymentService payments;
    private final DemoCustomers customers;

    BankApi(PaymentService payments, DemoCustomers customers) {
        this.payments = payments;
        this.customers = customers;
    }

    record SessionView(String role, String csrfHeader, String csrfToken, String username,
                       boolean needsCard, String linkedCard, CardView card) {}
    record CardView(String holder, String product, String lastFour, String account) {}
    record PayeeRequest(String iban, String recipient) {}
    record Registration(String username, String password) {}
    record CardSelection(String card) {}

    @GetMapping("/session")
    SessionView session(Authentication authentication, CsrfToken csrf) {
        String role = null;
        String username = null;
        if (authentication != null && !(authentication instanceof AnonymousAuthenticationToken)) {
            role = authentication.getAuthorities().iterator().next().getAuthority().replace("ROLE_", "");
            username = authentication.getName();
        }
        boolean registered = "CUSTOMER".equals(role) && !DemoCustomers.DEMO.equals(username);
        String linkedCard = registered ? customers.linkedCard(username) : null;
        CardView card = "CUSTOMER".equals(role) && DemoCustomers.DEMO.equals(username)
            ? new CardView("Mara Klein", "Demo-Girocard", "4821", "giro") : null;
        return new SessionView(role, csrf.getHeaderName(), csrf.getToken(), username,
            registered && linkedCard == null, linkedCard, card);
    }

    @PostMapping("/register")
    ResponseEntity<Void> register(@RequestBody Registration registration) {
        customers.register(registration.username(), registration.password());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/cards/link")
    ResponseEntity<Void> linkCard(Authentication auth, @RequestBody CardSelection selection) {
        customers.linkCard(auth.getName(), selection.card());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/banking/dashboard")
    PaymentService.Dashboard dashboard(Authentication auth) {
        return payments.dashboard(auth.getName());
    }

    @GetMapping("/banking/accounts/{id}/transactions")
    List<PaymentService.BookingView> transactions(Authentication auth, @PathVariable String id) {
        return payments.history(auth.getName(), id);
    }

    @GetMapping(value = "/banking/accounts/{id}/export", produces = "text/csv")
    ResponseEntity<String> export(Authentication auth, @PathVariable String id) {
        var csv = new StringBuilder("\ufeffBuchungszeit;Empfänger / Auftraggeber;Verwendungszweck;Betrag (EUR)\r\n");
        for (var item : payments.history(auth.getName(), id)) {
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
    PaymentService.PaymentView submit(Authentication auth, @RequestBody PaymentService.Draft draft) {
        return payments.submit(auth.getName(), draft);
    }

    @GetMapping("/banking/orders")
    List<PaymentService.PaymentView> orders(Authentication auth) {
        return payments.orders(auth.getName());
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

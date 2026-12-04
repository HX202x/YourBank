package de.yourbank;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class DemoCustomers {
    static final String DEMO = "mara.klein";
    static final String DEVICE = "freigabe";
    private final JdbcTemplate jdbc;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    DemoCustomers(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    static String normalize(String username) {
        return username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
    }

    static String accountId(String customer, String account) {
        return account == null || DEMO.equals(customer) ? account : customer + ":" + account;
    }

    String passwordHash(String username) {
        return jdbc.query("SELECT password_hash FROM demo_customer WHERE username = ?",
            (rs, row) -> rs.getString(1), username).stream().findFirst().orElse(null);
    }

    @Transactional
    public void register(String input, String password) {
        String username = normalize(input);
        if (!username.matches("[a-z0-9][a-z0-9._-]{2,19}") || DEMO.equals(username) || DEVICE.equals(username)) {
            throw new BankException("Wählen Sie einen freien Anmeldenamen mit 3 bis 20 Zeichen.");
        }
        if (password == null || password.length() < 12 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BankException("Das Passwort muss mindestens 12 Zeichen und höchstens 72 UTF-8-Bytes haben.");
        }
        int created = jdbc.update("""
            INSERT INTO demo_customer (username, password_hash) VALUES (?, ?)
            ON CONFLICT (username) DO NOTHING
            """, username, "{bcrypt}" + encoder.encode(password));
        if (created == 0) throw new BankException("Dieser Anmeldename ist bereits vergeben.");
        createAccount(username, "giro", "Girokonto", 410750);
        createAccount(username, "savings", "Tagesgeld", 780000);
    }

    private void createAccount(String username, String id, String label, long cents) {
        String account = accountId(username, id);
        jdbc.update("INSERT INTO bank_account (id, label, balance) VALUES (?, ?, ?)", account, label, cents);
        jdbc.update("""
            INSERT INTO booking (id, account_id, description, reference, cents, booked_at)
            VALUES (?, ?, 'Startguthaben', '', ?, now())
            """, UUID.randomUUID(), account, cents);
    }
}

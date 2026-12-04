package de.yourbank;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class DemoCustomers {
    static final String DEMO = "mara.klein";
    private static final Set<String> CARDS = Set.of("girocard", "debit");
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

    String linkedCard(String username) {
        return jdbc.query("SELECT linked_card FROM demo_customer WHERE username = ?",
            rs -> rs.next() ? rs.getString(1) : null, username);
    }

    boolean canUseBanking(String username) {
        return DEMO.equals(username) || linkedCard(username) != null;
    }

    @Transactional
    public void linkCard(String username, String card) {
        if (DEMO.equals(username)) throw new BankException("Die Kartenauswahl gilt für selbst registrierte Demokonten.");
        if (card == null || !CARDS.contains(card)) throw new BankException("Bitte wählen Sie eine Demokarte.");
        int linked = jdbc.update("""
            UPDATE demo_customer SET linked_card = ? WHERE username = ? AND linked_card IS NULL
            """, card, username);
        if (linked == 0 && !card.equals(linkedCard(username))) {
            throw new BankException("Für dieses Konto wurde bereits eine andere Demokarte verknüpft.");
        }
    }

    @Transactional
    public void register(String input, String password) {
        String username = normalize(input);
        if (!username.matches("[a-z0-9][a-z0-9._-]{2,19}") || DEMO.equals(username)) {
            throw new BankException("Wählen Sie einen freien Anmeldenamen mit 3 bis 20 Zeichen.");
        }
        if (password == null || password.codePointCount(0, password.length()) < 12
                || password.codePoints().noneMatch(Character::isUpperCase)
                || password.codePoints().noneMatch(Character::isLowerCase)
                || password.codePoints().noneMatch(Character::isDigit)
                || !password.matches("(?s).*[\\p{P}\\p{S}].*")) {
            throw new BankException("Das Passwort braucht mindestens 12 Zeichen, Groß- und Kleinbuchstaben, eine Ziffer und ein Sonderzeichen.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BankException("Das Passwort darf höchstens 72 UTF-8-Bytes lang sein.");
        }
        int created = jdbc.update("""
            INSERT INTO demo_customer (username, password_hash) VALUES (?, ?)
            ON CONFLICT (username) DO NOTHING
            """, username, "{bcrypt}" + encoder.encode(password));
        if (created == 0) throw new BankException("Dieser Anmeldename ist bereits vergeben.");
        jdbc.update("""
            INSERT INTO bank_account (id, label, balance) VALUES (?, 'Girokonto', 0), (?, 'Tagesgeld', 0)
            """, accountId(username, "giro"), accountId(username, "savings"));
    }
}

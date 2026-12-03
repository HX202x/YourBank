package de.yourbank;

import java.math.BigInteger;
import java.text.Normalizer;
import java.util.Locale;

final class PaymentRules {
    static final String DEMO_IBAN = "DE89370400440532013000";

    static String germanIban(String value) {
        String iban = value == null ? "" : value.replace(" ", "").toUpperCase(Locale.ROOT);
        if (!iban.matches("DE[0-9]{20}") || !new BigInteger(iban.substring(4) + "1314" + iban.substring(2, 4))
                .mod(BigInteger.valueOf(97)).equals(BigInteger.ONE)) {
            throw new BankException("Die deutsche IBAN ist ungültig.");
        }
        return iban;
    }

    static PayeeResult verify(String iban, String name) {
        if (!iban.equals(DEMO_IBAN)) return PayeeResult.UNAVAILABLE;
        String normalized = Normalizer.normalize(name, Normalizer.Form.NFKC).strip()
            .replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "lina becker" -> PayeeResult.MATCH;
            case "lina beker" -> PayeeResult.CLOSE_MATCH;
            default -> PayeeResult.NO_MATCH;
        };
    }

    static String text(String value, int min, int max, String field) {
        String result = value == null ? "" : value.strip();
        if (result.length() < min || result.length() > max || result.chars().anyMatch(Character::isISOControl)) {
            throw new BankException(field + " ist ungültig.");
        }
        return result;
    }

    private PaymentRules() {}
}

class BankException extends RuntimeException {
    BankException(String message) { super(message); }
}

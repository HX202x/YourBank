package de.yourbank;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class PaymentRulesTest {
    @Test
    void checksGermanIbanAndPayeeStates() {
        assertEquals(PaymentRules.DEMO_IBAN, PaymentRules.germanIban("de89 3704 0044 0532 0130 00"));
        assertThrows(BankException.class, () -> PaymentRules.germanIban("DE99370400440532013000"));
        assertEquals(PayeeResult.MATCH, PaymentRules.verify(PaymentRules.DEMO_IBAN, "  LINA   BECKER "));
        assertEquals(PayeeResult.CLOSE_MATCH, PaymentRules.verify(PaymentRules.DEMO_IBAN, "Lina Beker"));
        assertEquals(PayeeResult.NO_MATCH, PaymentRules.verify(PaymentRules.DEMO_IBAN, "Anderer Name"));
        assertEquals(PayeeResult.UNAVAILABLE, PaymentRules.verify("DE02120300000000202051", "Lina Becker"));
    }
}

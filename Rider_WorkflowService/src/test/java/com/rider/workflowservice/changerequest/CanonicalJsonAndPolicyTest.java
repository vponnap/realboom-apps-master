package com.rider.workflowservice.changerequest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.workflowservice.exception.WorkflowException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CanonicalJsonAndPolicyTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static JsonNode json(String text) {
        try {
            return MAPPER.readTree(text);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    @Test
    void theCanonicalFormSortsKeysDropsWhitespaceAndNormalisesNumbers() {
        assertEquals("{\"a\":1,\"b\":[1.5,\"x\",true,null],\"c\":{\"d\":0}}",
                CanonicalJson.canonical(json("{ \"c\": {\"d\": 0.0}, \"b\": [1.50, \"x\", true, null], \"a\": 1.0 }")));
    }

    @Test
    void theHashIgnoresKeyOrderAndNumberFormatButNotValues() {
        String reference = CanonicalJson.sha256(json("{\"a\":1,\"b\":2}"));
        assertEquals(reference, CanonicalJson.sha256(json("{\"b\":2.0,\"a\":1}")));
        assertNotEquals(reference, CanonicalJson.sha256(json("{\"a\":1,\"b\":3}")));
        assertEquals(64, reference.length());
    }

    @Test
    void theHashOfAKnownDocumentIsStable() {
        // sha256 of the text {"a":1} -- an owner in any language can reproduce this
        assertEquals("015abd7f5cc57a2dd94b7590f04ad8084273905ee33ec5cebeae62276a97f862", CanonicalJson.sha256(json("{\"a\": 1}")));
    }

    @Test
    void stringsKeepTheirJsonEscaping() {
        assertEquals("{\"k\":\"a\\\"b\\n\"}", CanonicalJson.canonical(json("{\"k\":\"a\\\"b\\n\"}")));
    }

    @Test
    void aCallbackMustBeAnAbsoluteHttpOrHttpsUrlWithAHost() {
        CallbackUrlPolicy policy = new CallbackUrlPolicy("");
        assertDoesNotThrow(() -> policy.validate("http://pricing:9017/internal/change"));
        assertDoesNotThrow(() -> policy.validate("https://owner.example.com/apply"));
        assertThrows(WorkflowException.class, () -> policy.validate("ftp://owner.example.com/apply"));
        assertThrows(WorkflowException.class, () -> policy.validate("/relative/path"));
        assertThrows(WorkflowException.class, () -> policy.validate("javascript:alert(1)"));
        assertThrows(WorkflowException.class, () -> policy.validate("http://"));
        assertThrows(WorkflowException.class, () -> policy.validate("not a url"));
        assertThrows(WorkflowException.class, () -> policy.validate("https://user:pass@owner.example.com/apply"));
        assertThrows(WorkflowException.class, () -> policy.validate(null));
        assertThrows(WorkflowException.class, () -> policy.validate("  "));
    }

    @Test
    void whenHostsAreListedOnlyThoseAreAllowed() {
        CallbackUrlPolicy policy = new CallbackUrlPolicy(" pricing , *.internal.example.com ,, ");
        assertDoesNotThrow(() -> policy.validate("http://pricing:9017/x"));
        assertDoesNotThrow(() -> policy.validate("http://PRICING/x"));
        assertDoesNotThrow(() -> policy.validate("https://a.internal.example.com/x"));
        assertThrows(WorkflowException.class, () -> policy.validate("https://internal.example.com/x"));
        assertThrows(WorkflowException.class, () -> policy.validate("https://evil.com/x"));
        assertThrows(WorkflowException.class, () -> policy.validate("https://evilinternal.example.com.attacker.io/x"));
    }
}

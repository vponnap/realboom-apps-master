package com.railcab.train.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcProperties;
import com.railcab.train.irctc.IrctcResult;
import org.mockito.Mockito;

/** Shared test helpers: a mocked {@link IrctcClient} and canned JSON. */
final class SearchTestSupport {

    static final ObjectMapper MAPPER = new ObjectMapper();
    static final IrctcProperties PROPS = new IrctcProperties(
            "http://irctc.test/enq", "http://irctc.test/tkt", "http://irctc.test/tabkh", "http://irctc.test/userreg",
            "http://irctc.test/auth", "http://irctc.test/profile", "http://irctc.test/wsap",
            "user", "pass", "MASTER", "LOGIN", "TXN");

    private SearchTestSupport() {
    }

    static IrctcClient client() {
        IrctcClient c = Mockito.mock(IrctcClient.class);
        Mockito.when(c.properties()).thenReturn(PROPS);
        return c;
    }

    static JsonNode json(String s) {
        try {
            return MAPPER.readTree(s);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    static IrctcResult ok(String body) {
        return IrctcResult.ok(200, json(body));
    }

    static IrctcResult fail(IrctcResult.Kind kind) {
        return IrctcResult.failure(kind, kind == IrctcResult.Kind.HTTP_ERROR ? 500 : 0, "x");
    }
}

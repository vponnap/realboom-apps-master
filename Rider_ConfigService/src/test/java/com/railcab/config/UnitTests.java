package com.railcab.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.config.changerequest.CanonicalJson;
import com.railcab.config.config.MakerCheckerStartupGuard;
import com.railcab.config.content.ContentSupport;

/** Pure unit tests: canonical JSON, version comparison, the maker-checker start-up rule. */
class UnitTests {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void canonicalJsonMatchesTheWorkflowServiceForm() throws Exception {
        assertThat(CanonicalJson.canonical(mapper.readTree("{\"b\": 2.0, \"a\": 1}"))).isEqualTo("{\"a\":1,\"b\":2}");
        assertThat(CanonicalJson.canonical(mapper.readTree("{\"x\":[1.50,0.0,-0,true,null,\"s\\\"q\"]}")))
                .isEqualTo("{\"x\":[1.5,0,0,true,null,\"s\\\"q\"]}");
        assertThat(CanonicalJson.sha256(mapper.readTree("{\"a\":1}")))
                .isEqualTo(CanonicalJson.sha256(mapper.readTree("{ \"a\" : 1.0 }")))
                .hasSize(64).matches("[0-9a-f]{64}");
    }

    @Test
    void versionsCompareNumericallyPerSegment() {
        assertThat(ContentSupport.compareVersions("2.10.0", "2.9.9")).isPositive();
        assertThat(ContentSupport.compareVersions("2.0", "2.0.0")).isZero();
        assertThat(ContentSupport.compareVersions("1.9.9", "2.0.0")).isNegative();
        assertThat(ContentSupport.compareVersions("2.0.0-beta", "2.0.0")).isZero();
    }

    @Test
    void makerCheckerMayOnlyBeSwitchedOffInLocalProfiles() {
        assertThat(MakerCheckerStartupGuard.offSwitchAllowed(Set.of("dev"))).isTrue();
        assertThat(MakerCheckerStartupGuard.offSwitchAllowed(Set.of("dev", "postgres"))).isTrue();
        assertThat(MakerCheckerStartupGuard.offSwitchAllowed(Set.of("local", "test", "vault"))).isTrue();
        assertThat(MakerCheckerStartupGuard.offSwitchAllowed(Set.of("prod", "postgres"))).isFalse();
        assertThat(MakerCheckerStartupGuard.offSwitchAllowed(Set.of("dev", "prod"))).isFalse();
        assertThat(MakerCheckerStartupGuard.offSwitchAllowed(Set.of("uat"))).isFalse();
        assertThat(MakerCheckerStartupGuard.offSwitchAllowed(Set.of())).isFalse();
        assertThat(MakerCheckerStartupGuard.offSwitchAllowed(Set.of("postgres"))).isFalse();
    }
}

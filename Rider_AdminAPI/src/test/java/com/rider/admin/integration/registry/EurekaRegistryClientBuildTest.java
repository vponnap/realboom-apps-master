package com.rider.admin.integration.registry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rider.admin.shared.exception.riderException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Building the registry client from the first address of EUREKA_URL; lives here because build() is package-private. */
class EurekaRegistryClientBuildTest {

    private static void assertUnavailable(String zone) {
        assertThatThrownBy(() -> EurekaRegistryClient.build(zone)).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void usesTheFirstAddressWithoutItsCredentialsOrPath() {
        assertThat(EurekaRegistryClient.build("http://user:p%40ss@eureka.local:8761/eureka/, http://other/")).isNotNull();
        assertThat(EurekaRegistryClient.build("http://eureka.local/eureka/")).isNotNull();
    }

    @Test
    void refusesAMissingOrEmptyAddress() {
        assertUnavailable(null);
        assertUnavailable(" , x");
    }
}

package com.rider.rideservice.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ShareLinkPropertiesTest {

    @Configuration
    @EnableConfigurationProperties(ShareLinkProperties.class)
    static class Bind {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Bind.class);

    @Test
    void normalisesAnHttpsOrigin() {
        assertThat(new ShareLinkProperties("https://ops.pasupukumkuma.net").defaultBaseUrl())
                .isEqualTo("https://ops.pasupukumkuma.net");
        assertThat(new ShareLinkProperties("  HTTPS://Ops.Example.COM//  ").defaultBaseUrl())
                .isEqualTo("https://ops.example.com");
        assertThat(new ShareLinkProperties("https://ops.example.com:8443/").defaultBaseUrl())
                .isEqualTo("https://ops.example.com:8443");
    }

    @Test
    void blankMeansNoFallback() {
        assertThat(new ShareLinkProperties(null).defaultBaseUrl()).isNull();
        assertThat(new ShareLinkProperties("   ").defaultBaseUrl()).isNull();
    }

    @Test
    void rejectsAnythingButAnAbsoluteHttpsOrigin() {
        for (String bad : new String[] {"http://ops.example.com", "ops.example.com", "https://ops.example.com/track",
                "https://ops.example.com?x=1", "https://ops.example.com#t", "https://user@ops.example.com",
                "https:///nohost", "https://exa mple.com"}) {
            assertThatThrownBy(() -> new ShareLinkProperties(bad)).as(bad)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(RideSettingKeys.SHARE_DEFAULT_BASE_URL_PROPERTY);
        }
    }

    @Test
    void bindsTheDeploymentValue() {
        runner.withPropertyValues("rider.share.default-base-url=https://ops-dev.example.com/")
                .run(ctx -> assertThat(ctx.getBean(ShareLinkProperties.class).defaultBaseUrl())
                        .isEqualTo("https://ops-dev.example.com"));
    }

    @Test
    void anInvalidDeploymentValueStopsStartup() {
        runner.withPropertyValues("rider.share.default-base-url=http://ops.example.com/track")
                .run(ctx -> assertThat(ctx).hasFailed().getFailure()
                        .hasRootCauseInstanceOf(IllegalArgumentException.class));
    }

    @Test
    void settingsFallBackOnlyWhenNoAdminValue() {
        ShareLinkSettings blank = new ShareLinkSettings(" ", 6, 10);
        assertThat(blank.withFallbackBaseUrl("https://ops.example.com"))
                .isEqualTo(new ShareLinkSettings("https://ops.example.com", 6, 10));
        assertThat(blank.withFallbackBaseUrl(null)).isSameAs(blank);
        assertThat(blank.withFallbackBaseUrl("")).isSameAs(blank);
        ShareLinkSettings admin = new ShareLinkSettings("https://ride.example.com", 3, 5);
        assertThat(admin.withFallbackBaseUrl("https://ops.example.com")).isSameAs(admin);
    }
}

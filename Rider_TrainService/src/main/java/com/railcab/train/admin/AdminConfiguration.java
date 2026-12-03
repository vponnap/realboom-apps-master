package com.railcab.train.admin;

import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.TenantIdPropagation;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.railcab.train.admin.uam.UamDirectoryConstants;
import com.railcab.train.admin.uam.UamDirectoryProperties;
import com.railcab.train.admin.uam.UamUserDirectory;
import com.railcab.train.config.TrainSecurityProperties;
import io.netty.channel.ChannelOption;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Clock;

/** Wiring of the admin module's replaceable ports. */
@Configuration
public class AdminConfiguration {

    private static final Logger log = LoggerFactory.getLogger(AdminConfiguration.class);

    /**
     * The UAM-backed user directory, used unless {@code railcab.train.uam.enabled=false}. With no
     * {@code railcab.train.uam.url} it logs a warning and answers nobody (instead of calling a guessed address).
     * Declared before the no-op fallback so that fallback sees it.
     *
     * @param builder    the WebClient builder
     * @param properties directory settings
     * @param security   token settings (the shared JWT secret)
     * @return the directory
     */
    @Bean
    @ConditionalOnProperty(prefix = "railcab.train.uam", name = "enabled", havingValue = "true", matchIfMissing = true)
    public UserDirectory uamUserDirectory(WebClient.Builder builder, UamDirectoryProperties properties,
                                          TrainSecurityProperties security) {
        WebClient client = null;
        if (properties.url().isBlank()) {
            log.warn("train.uam-directory.disabled reason=railcab.train.uam.url-not-configured "
                    + "(set UAM_SERVICE_URL, or railcab.train.uam.enabled=false to silence this)");
        } else {
            HttpClient http = HttpClient.create()
                    .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, (int) properties.connectTimeout().toMillis())
                    .responseTimeout(properties.callTimeout());
            client = builder.clone().baseUrl(properties.url())
                    .clientConnector(new ReactorClientHttpConnector(http))
                    .filter(CorrelationIdPropagation.filter()).filter(TenantIdPropagation.filter())
                    .build();
        }
        ResilientCaller caller = new ResilientCaller(UamDirectoryConstants.CALLER_NAME,
                ResilienceProfile.defaults().withCallTimeout(properties.callTimeout()));
        return new UamUserDirectory(client, caller, security.jwtSecret(), properties, Clock.systemUTC());
    }

    /**
     * Fallback user directory used when the UAM-backed one is disabled.
     *
     * @return a directory that knows nobody
     */
    @Bean
    @ConditionalOnMissingBean(UserDirectory.class)
    public UserDirectory noopUserDirectory() {
        return new NoopUserDirectory();
    }
}

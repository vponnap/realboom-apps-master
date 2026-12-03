package com.railcab.searchsync.golden;

import static org.assertj.core.api.Assertions.assertThat;

import com.railcab.searchsync.config.SearchSyncProperties;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.PropertySourcesPlaceholdersResolver;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

/** Pins the shipped source-zone defaults (see README, "Source zones") and that each *_SOURCE_ZONE variable overrides its default. */
class ShippedJobZonesTest {

    private static SearchSyncProperties bind(java.util.Map<String, Object> overrides) throws Exception {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader().load("jobs", new ClassPathResource("searchsync-jobs.yml"));
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("overrides", overrides));
        sources.forEach(env.getPropertySources()::addLast);
        return new Binder(ConfigurationPropertySources.get(env), new PropertySourcesPlaceholdersResolver(env))
                .bind("searchsync", SearchSyncProperties.class).get();
    }

    @Test
    void defaultsFollowTheLegacyZoneOfEachSourceService() throws Exception {
        SearchSyncProperties props = bind(java.util.Map.of());

        assertThat(props.connections().get("uam-postgres").zone()).isEqualTo("UTC");
        assertThat(props.connections().get("dms-postgres").zone()).isEqualTo("UTC");
        assertThat(props.connections().get("nms-sql").zone()).isEqualTo("Asia/Kolkata");
        assertThat(props.connections().get("matrimony-sql").zone()).isEqualTo("UTC");
    }

    @Test
    void environmentVariablesOverrideTheDefaults() throws Exception {
        SearchSyncProperties props = bind(java.util.Map.of(
                "UAM_SOURCE_ZONE", "Asia/Kolkata", "NMS_SOURCE_ZONE", "UTC",
                "DMS_SOURCE_ZONE", "Europe/London", "MATRIMONY_SOURCE_ZONE", "Asia/Kolkata"));

        assertThat(props.connections().get("uam-postgres").zone()).isEqualTo("Asia/Kolkata");
        assertThat(props.connections().get("nms-sql").zone()).isEqualTo("UTC");
        assertThat(props.connections().get("dms-postgres").zone()).isEqualTo("Europe/London");
        assertThat(props.connections().get("matrimony-sql").zone()).isEqualTo("Asia/Kolkata");
    }
}

package com.railcab.searchsync.golden;

import static org.assertj.core.api.Assertions.assertThat;

import com.railcab.searchsync.adapter.out.jdbc.JdbcConnections;
import com.railcab.searchsync.adapter.out.jdbc.JdbcSourceReaderFactory;
import com.railcab.searchsync.adapter.out.mongo.MongoConnections;
import com.railcab.searchsync.adapter.out.mongo.MongoSourceReaderFactory;
import com.railcab.searchsync.config.JobSpecMapper;
import com.railcab.searchsync.config.SearchSyncProperties;
import com.railcab.searchsync.domain.job.JobSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.PropertySourcesPlaceholdersResolver;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

/** The shipped job definitions pass the real source factories' identifier and fragment checks (no injection-shaped content). */
class ShippedJobsValidationTest {

    @Test
    void everyShippedJobPassesItsSourceFactoryValidation() throws Exception {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader().load("jobs", new ClassPathResource("searchsync-jobs.yml"));
        StandardEnvironment env = new StandardEnvironment();
        sources.forEach(env.getPropertySources()::addLast);
        SearchSyncProperties props = new Binder(ConfigurationPropertySources.get(env), new PropertySourcesPlaceholdersResolver(env))
                .bind("searchsync", SearchSyncProperties.class).get();
        JobSpecMapper catalog = new JobSpecMapper(props.jobs(), "railcab-search");
        MongoSourceReaderFactory mongo = new MongoSourceReaderFactory(new MongoConnections(Map.of()));
        JdbcSourceReaderFactory jdbc = new JdbcSourceReaderFactory(new JdbcConnections(Map.of()));
        List<String> checked = new ArrayList<>();
        for (String name : catalog.names()) {
            JobSpec job = catalog.require(name);
            if (job.source().type().equals("mongodb")) {
                mongo.validate(job.source());
            } else {
                jdbc.validate(job.source());
            }
            checked.add(name);
        }
        assertThat(checked).hasSize(18);
    }
}

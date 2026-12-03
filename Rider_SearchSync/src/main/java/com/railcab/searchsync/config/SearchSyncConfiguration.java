package com.railcab.searchsync.config;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.railcab.searchsync.adapter.in.batch.SyncJobFactory;
import com.railcab.searchsync.adapter.in.batch.SyncServices;
import com.railcab.searchsync.adapter.in.cli.LaunchOnStartup;
import com.railcab.searchsync.adapter.in.cli.SyncRunner;
import com.railcab.searchsync.adapter.out.elasticsearch.ElasticsearchIndexGateway;
import com.railcab.searchsync.adapter.out.elasticsearch.SpringDataDocumentSerializer;
import com.railcab.searchsync.adapter.out.jdbc.JdbcConnections;
import com.railcab.searchsync.adapter.out.jdbc.JdbcSourceReaderFactory;
import com.railcab.searchsync.adapter.out.metadata.JdbcRejectedRecordStore;
import com.railcab.searchsync.adapter.out.metadata.JdbcWatermarkStore;
import com.railcab.searchsync.adapter.out.metrics.MicrometerSyncMetrics;
import com.railcab.searchsync.adapter.out.metrics.OtlpFinalFlush;
import com.railcab.searchsync.adapter.out.mongo.MongoConnections;
import com.railcab.searchsync.adapter.out.mongo.MongoSourceReaderFactory;
import com.railcab.searchsync.application.mapping.FieldMapper;
import com.railcab.searchsync.application.mapping.TransformEngine;
import com.railcab.searchsync.application.plan.JobCatalog;
import com.railcab.searchsync.application.plan.JobPlanner;
import com.railcab.searchsync.application.plan.SourceRegistry;
import com.railcab.searchsync.application.sync.Sleeper;
import com.railcab.searchsync.domain.document.DocumentSerializer;
import com.railcab.searchsync.domain.index.SearchIndexGateway;
import com.railcab.searchsync.domain.job.ConnectionSpec;
import com.railcab.searchsync.domain.job.SyncSettings;
import com.railcab.searchsync.domain.metrics.SyncMetrics;
import com.railcab.searchsync.domain.rules.ValueTransformer;
import com.railcab.searchsync.domain.source.SourceReaderFactory;
import com.railcab.searchsync.domain.store.RejectedRecordStore;
import com.railcab.searchsync.domain.store.WatermarkStore;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.infrastructure.support.transaction.ResourcelessTransactionManager;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Wiring only: builds the adapters from the configuration and hands them to the application layer. Source types are
 * discovered as beans: a new {@link SourceReaderFactory} bean is picked up by the registry without touching this class.
 */
@Configuration(proxyBeanMethods = false)
public class SearchSyncConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    SyncSettings syncSettings(SearchSyncProperties props) {
        return new SyncSettings(props.index().name(), props.incremental().overlap(), props.dateRange().maxSpan(),
                props.reconcile().maxDeletions(), props.reconcile().maxDeletionRatio(), props.parity().sampleSize(),
                props.parity().tolerance(), props.retention().rejectedDays(), props.index().shards(), props.index().replicas());
    }

    @Bean
    Map<String, ConnectionSpec> connectionSpecs(SearchSyncProperties props) {
        Map<String, ConnectionSpec> specs = new HashMap<>();
        props.connections().forEach((name, c) -> specs.put(name, new ConnectionSpec(name, c.type(), c.url(), c.username(),
                c.password(), c.database(), c.zone() == null || c.zone().isBlank() ? null : ZoneId.of(c.zone()), c.options())));
        return specs;
    }

    @Bean(destroyMethod = "close")
    MongoConnections mongoConnections(Map<String, ConnectionSpec> connectionSpecs) {
        return new MongoConnections(ofType(connectionSpecs, MongoSourceReaderFactory.TYPE));
    }

    @Bean(destroyMethod = "close")
    JdbcConnections jdbcConnections(Map<String, ConnectionSpec> connectionSpecs) {
        return new JdbcConnections(ofType(connectionSpecs, JdbcSourceReaderFactory.TYPE));
    }

    @Bean
    SourceReaderFactory mongoSourceReaderFactory(MongoConnections connections) {
        return new MongoSourceReaderFactory(connections);
    }

    @Bean
    SourceReaderFactory jdbcSourceReaderFactory(JdbcConnections connections) {
        return new JdbcSourceReaderFactory(connections);
    }

    @Bean
    SourceRegistry sourceRegistry(List<SourceReaderFactory> factories) {
        return new SourceRegistry(factories);
    }

    @Bean
    JobCatalog jobCatalog(SearchSyncProperties props) {
        return new JobSpecMapper(props.jobs(), props.index().name());
    }

    @Bean
    FieldMapper fieldMapper(ObjectProvider<ValueTransformer> transformers) {
        Map<String, ValueTransformer> byName = transformers.orderedStream()
                .collect(Collectors.toMap(ValueTransformer::name, t -> t));
        return new FieldMapper(new TransformEngine(byName));
    }

    @Bean
    JobPlanner jobPlanner(SourceRegistry registry, Map<String, ConnectionSpec> connectionSpecs,
                          ObjectProvider<ValueTransformer> transformers, SyncSettings settings) {
        Set<String> usable = connectionSpecs.values().stream().filter(c -> c.url() != null && !c.url().isBlank())
                .map(ConnectionSpec::name).collect(Collectors.toSet());
        return new JobPlanner(registry, usable,
                transformers.orderedStream().map(ValueTransformer::name).collect(Collectors.toSet()), settings);
    }

    @Bean
    DocumentSerializer documentSerializer(ElasticsearchOperations operations) {
        return new SpringDataDocumentSerializer(operations.getElasticsearchConverter());
    }

    @Bean
    SearchIndexGateway searchIndexGateway(ElasticsearchClient client, ElasticsearchOperations operations) {
        return new ElasticsearchIndexGateway(client, operations);
    }

    @Bean
    WatermarkStore watermarkStore(JdbcClient jdbc, Clock clock) {
        return new JdbcWatermarkStore(jdbc, clock);
    }

    @Bean
    RejectedRecordStore rejectedRecordStore(JdbcClient jdbc, PlatformTransactionManager transactions) {
        return new JdbcRejectedRecordStore(jdbc, transactions);
    }

    @Bean
    SyncMetrics syncMetrics(MeterRegistry registry) {
        return new MicrometerSyncMetrics(registry);
    }

    @Bean
    OtlpFinalFlush otlpFinalFlush(MeterRegistry registry) {
        return new OtlpFinalFlush(registry);
    }

    @Bean
    SyncServices syncServices(SearchIndexGateway gateway, DocumentSerializer serializer, WatermarkStore watermarks,
                              RejectedRecordStore rejected, SyncSettings settings, FieldMapper mapper, Clock clock) {
        return new SyncServices(gateway, serializer, watermarks, rejected, settings, Sleeper.SYSTEM, mapper, clock);
    }

    @Bean
    SyncJobFactory syncJobFactory(JobRepository repository, SyncServices services) {
        return new SyncJobFactory(repository, new ResourcelessTransactionManager(), services);
    }

    @Bean
    SyncRunner syncRunner(JobCatalog catalog, JobPlanner planner, SyncJobFactory jobs, JobOperator operator, SyncMetrics metrics,
                          RejectedRecordStore rejected, Clock clock, SyncSettings settings) {
        return new SyncRunner(catalog, planner, jobs, operator, metrics, rejected, clock, settings.rejectedRetentionDays());
    }

    @Bean
    @ConditionalOnProperty(prefix = "searchsync.launch", name = "enabled", havingValue = "true", matchIfMissing = true)
    LaunchOnStartup launchOnStartup(SyncRunner runner) {
        return new LaunchOnStartup(runner);
    }

    private static Map<String, ConnectionSpec> ofType(Map<String, ConnectionSpec> all, String type) {
        return all.entrySet().stream().filter(e -> e.getValue().type().equalsIgnoreCase(type))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }
}

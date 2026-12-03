package com.railcab.reports.configuration.cache;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import io.lettuce.core.ClientOptions;
import io.netty.handler.ssl.util.InsecureTrustManagerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisClusterConfiguration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.annotation.CachingConfigurer;

import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

@Configuration
public class RedisConfig implements CachingConfigurer {

	@Value("${spring.data.redis.host}")
	private String redisHost;

	@Value("${spring.data.redis.port}")
	private int redisPort;

	@Value("${spring.data.redis.username}")
	private String redisUsername;

	@Value("${spring.data.redis.password}")
	private String redisPassword;

	@Value("${spring.redis.lettuce.poolsize}")
	private String redisLettucePoolsize = "256";

	@Value("${spring.redis.incluster.nodes:}")
	private String redisClusterNodes;

	/**
	 * Lifetime of an entry in a cache without its own TTL below (e.g. the per-entity caches of
	 * CoreReportsMongoTemplate). Before this, such entries never expired and the cache only grew.
	 */
	@Value("${reports.cache.default-ttl:PT30M}")
	private Duration defaultCacheTtl;

	@Value("${spring.redis.withtls}")
	private Boolean redisWithTls = Boolean.FALSE;

	@Bean
	public LettuceClientConfiguration lettuceClientConfiguration() {

		LettuceClientConfiguration.LettuceClientConfigurationBuilder builder = LettuceClientConfiguration.builder()
				.commandTimeout(Duration.ofMillis(1000)).shutdownTimeout(Duration.ofMillis(100))
				.clientOptions(ClientOptions.builder().autoReconnect(false).build());
		if (redisWithTls) {
			builder = builder.useSsl().disablePeerVerification().and();
		}
		return builder.build();
	}

	@Bean
	public RedisConnectionFactory redisConnectionFactory() {
		if (redisClusterNodes != null && !redisClusterNodes.isBlank()) {
			RedisClusterConfiguration clusterConfig = new RedisClusterConfiguration(
					Arrays.asList(redisClusterNodes.split(",")));

			if (redisUsername != null && !redisUsername.isBlank() && redisPassword != null
					&& !redisPassword.isBlank()) {
				clusterConfig.setUsername(redisUsername);
				clusterConfig.setPassword(RedisPassword.of(redisPassword));
			}
			return new LettuceConnectionFactory(clusterConfig, lettuceClientConfiguration());
		}
		RedisStandaloneConfiguration config = new RedisStandaloneConfiguration();
		config.setHostName(redisHost);
		config.setPort(redisPort);

		if (redisUsername != null && !redisUsername.isBlank() && redisPassword != null && !redisPassword.isBlank()) {
			config.setUsername(redisUsername);
			config.setPassword(RedisPassword.of(redisPassword));
		}
		return new LettuceConnectionFactory(config, lettuceClientConfiguration());
	}

    @Bean
    public CacheManager cacheManager(RedisConnectionFactory redisConnectionFactory) {

        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

        objectMapper.activateDefaultTyping(
            objectMapper.getPolymorphicTypeValidator(),
            ObjectMapper.DefaultTyping.NON_FINAL
        );

        GenericJackson2JsonRedisSerializer serializer =
            new GenericJackson2JsonRedisSerializer(objectMapper);

        Map<String, RedisCacheConfiguration> cacheConfigurations = new HashMap<>();

        RedisCacheConfiguration shortLived = RedisCacheConfiguration.defaultCacheConfig()
            .entryTtl(Duration.ofMinutes(5))
            .serializeValuesWith(
                RedisSerializationContext.SerializationPair.fromSerializer(serializer)
            );

        RedisCacheConfiguration mediumLived = RedisCacheConfiguration.defaultCacheConfig()
            .entryTtl(Duration.ofMinutes(15))
            .serializeValuesWith(
                RedisSerializationContext.SerializationPair.fromSerializer(serializer)
            );

        cacheConfigurations.put(CacheNames.REPORT_SPEC_BY_PRODUCT_OUTPUT, shortLived);
        cacheConfigurations.put(CacheNames.REPORT_CONFIG_BY_ID, mediumLived);
        cacheConfigurations.put(CacheNames.REPORT_CONFIG_BY_PRODUCT, mediumLived);
        cacheConfigurations.put(CacheNames.REPORT_CONFIG_PAGE, shortLived);
        cacheConfigurations.put(CacheNames.REPORT_FORMATS_BY_PRODUCT, mediumLived);
        cacheConfigurations.put(CacheNames.SYSTEM_CONFIG_BY_PRODUCT, mediumLived);

        return RedisCacheManager.builder(RedisCacheWriter.nonLockingRedisCacheWriter(redisConnectionFactory))
            .withInitialCacheConfigurations(cacheConfigurations)
            .cacheDefaults(RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(defaultCacheTtl)
                .disableCachingNullValues()
                .serializeKeysWith(
                    RedisSerializationContext.SerializationPair.fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(
                    RedisSerializationContext.SerializationPair.fromSerializer(serializer)))
            .transactionAware()
            .build();
    }
    @Bean
    @Lazy
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {

        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

        objectMapper.activateDefaultTyping(
            objectMapper.getPolymorphicTypeValidator(),
            ObjectMapper.DefaultTyping.NON_FINAL
        );

        GenericJackson2JsonRedisSerializer serializer =
            new GenericJackson2JsonRedisSerializer(objectMapper);

        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);
        template.setKeySerializer(new StringRedisSerializer());
        template.setHashKeySerializer(new StringRedisSerializer());
        template.setValueSerializer(serializer);
        template.afterPropertiesSet();

        return template;
    }
	@Bean
	@Lazy
	public StreamOperations<String, Object, Object> streamOperations(RedisTemplate<String, Object> redisTemplate) {
		return redisTemplate.opsForStream();
	}

    @Override
    public CacheErrorHandler errorHandler() {
        return new RedisCacheErrorHandler();
    }

}

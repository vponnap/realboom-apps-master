package com.railcab.reports;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;

@TestConfiguration
public class TestMongoConfig {

	@Bean("mongoTemplate")
	@Primary
	public MongoTemplate mongoTemplate() {
		MongoTemplate mongoTemplate = mock(MongoTemplate.class);
		MappingMongoConverter converter = mock(MappingMongoConverter.class);
		when(mongoTemplate.getConverter()).thenReturn(converter);
		return mongoTemplate;
	}

	@Bean("secondaryMongoTemplate")
	public MongoTemplate secondaryMongoTemplate() {
		MongoTemplate mongoTemplate = mock(MongoTemplate.class);
		MappingMongoConverter converter = mock(MappingMongoConverter.class);
		when(mongoTemplate.getConverter()).thenReturn(converter);
		return mongoTemplate;
	}
}

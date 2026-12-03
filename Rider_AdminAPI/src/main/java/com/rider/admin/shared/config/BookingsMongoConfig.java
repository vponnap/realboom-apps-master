package com.rider.admin.shared.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.mongodb.ConnectionString;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.core.MongoTemplate;

@Configuration
@ConditionalOnProperty(prefix = "rider.admin.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class BookingsMongoConfig {

    @Bean(destroyMethod = "close")
    public MongoClient bookingsMongoClient(
            @Value("${rider.bookings.mongodb.uri:mongodb://localhost:27017/rider}") String uri
    ) {
        return MongoClients.create(uri);
    }

    @Bean
    public MongoTemplate bookingsMongoTemplate(
            @Qualifier("bookingsMongoClient") MongoClient mongoClient,
            @Value("${rider.bookings.mongodb.uri:mongodb://localhost:27017/rider}") String uri
    ) {
        ConnectionString connectionString = new ConnectionString(uri);
        return new MongoTemplate(mongoClient, connectionString.getDatabase());
    }
}

package com.railcab.traintest.mongo;

import com.railcab.train.config.MongoModeConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;

/**
 * Minimal configuration for the MongoDB adapter tests: only the Mongo adapters, their Spring Data
 * repositories, the id sequence and the Mongo lock are loaded, against an embedded MongoDB. No
 * controllers, security, IRCTC or Razorpay properties are needed.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@EnableMongoRepositories("com.railcab.train")
@Import({MongoModeConfiguration.class, com.railcab.train.config.TrainMoneyProperties.class})
@ComponentScan(basePackages = {
        "com.railcab.train.persistence.mongo",
        "com.railcab.train.booking.repository.mongo",
        "com.railcab.train.cancellation.repository.mongo",
        "com.railcab.train.commission.repository.mongo",
        "com.railcab.train.account.repository.mongo",
        "com.railcab.train.traveluser.repository.mongo",
        "com.railcab.train.reportjob.repository.mongo",
        "com.railcab.train.lock"
})
public class MongoPersistenceTestApplication {
}

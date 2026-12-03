package com.railcab.traintest;

import com.railcab.train.account.repository.IrctcAccountJpaAdapter;
import com.railcab.train.booking.repository.TrainBookingJpaAdapter;
import com.railcab.train.cancellation.repository.TrainCancellationJpaAdapter;
import com.railcab.train.commission.repository.TrainClassCommissionJpaAdapter;
import com.railcab.train.reportjob.repository.ReportJobJpaAdapter;
import com.railcab.train.traveluser.repository.TravelUserJpaAdapter;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * Minimal configuration for the repository tests: it scans only entities and Spring Data
 * repositories and imports the five JPA adapters, so no controllers, security, IRCTC or Razorpay
 * properties are required. Redis, Eureka and Vault are disabled by {@code application-test.properties}.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@EntityScan("com.railcab.train")
@EnableJpaRepositories("com.railcab.train")
@Import({TrainBookingJpaAdapter.class, TrainCancellationJpaAdapter.class, TrainClassCommissionJpaAdapter.class,
        IrctcAccountJpaAdapter.class, TravelUserJpaAdapter.class, ReportJobJpaAdapter.class,
        com.railcab.train.config.TrainMoneyProperties.class})
public class PersistenceTestApplication {
}

package com.railcab.train;

import com.railcab.train.payment.TrainPaymentGateway;
import com.railcab.train.refund.TrainRefundUseCase;
import com.railcab.train.irctc.IrctcBookingStatusLookup;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Boots the whole application (H2 in place of Postgres, no Redis traffic, no Eureka or Vault) to prove
 * every bean is wired: the cross-feature ports (refund, payment gateway, IRCTC status lookup), security,
 * the controllers and the scheduler. The schema comes from the entities here; the Flyway SQL is checked
 * separately against a real Postgres.
 */
@SpringBootTest(classes = TrainServiceApplication.class, properties = {
        "spring.profiles.active=dev,test",
        "spring.datasource.url=jdbc:h2:mem:train_ctx;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "railcab.train.persistence.type=postgres",
        "railcab.train.reconciliation.enabled=false",
        "railcab.train.report-jobs.enabled=false",
        "management.tracing.enabled=false",
        "management.otlp.metrics.export.enabled=false",
        "management.opentelemetry.tracing.export.otlp.enabled=false"
})
class ApplicationContextTest {

    @Autowired
    private ApplicationContext context;

    @Test
    void theWholeApplicationWires() {
        assertThat(context.getBeansOfType(TrainRefundUseCase.class)).hasSize(1);
        // PostgreSQL: the dashboard rollup and its scheduled job are wired.
        assertThat(context.getBeansOfType(com.railcab.train.admin.dashboard.rollup.TrainDashboardRollupService.class)).hasSize(1);
        assertThat(context.getBeansOfType(com.railcab.train.admin.dashboard.rollup.TrainDashboardRollupJob.class)).hasSize(1);
        assertThat(context.getBeansOfType(TrainPaymentGateway.class)).hasSize(1);
        assertThat(context.getBeansOfType(IrctcBookingStatusLookup.class)).hasSize(1);
    }
}

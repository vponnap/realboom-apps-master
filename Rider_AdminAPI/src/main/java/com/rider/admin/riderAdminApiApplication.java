package com.rider.admin;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.rider.admin.shared.config.AwsProperties;
import com.rider.admin.shared.config.CorsProperties;
import com.rider.admin.shared.config.JwtProperties;
import com.rider.admin.shared.config.RateLimitProperties;
import com.rider.admin.shared.config.RazorpayProperties;
import com.rider.admin.shared.money.MoneyProperties;
import com.rider.admin.shared.time.RailcabTimeProperties;

@SpringBootApplication
@EnableScheduling
@EnableAsync
@EnableConfigurationProperties({
    JwtProperties.class,
    CorsProperties.class,
    RateLimitProperties.class,
    AwsProperties.class,
    RazorpayProperties.class,
    RailcabTimeProperties.class,
    MoneyProperties.class,
    com.rider.admin.audit.outbox.AuditOutboxProperties.class
})
public class riderAdminApiApplication {
    public static void main(String[] args) {
        SpringApplication.run(riderAdminApiApplication.class, args);
    }
}

package com.rider.onboardingservice;

import com.rider.onboardingservice.security.AdminJwtProperties;
import com.rider.onboardingservice.security.JwtProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({JwtProperties.class, AdminJwtProperties.class,
        com.rider.onboardingservice.config.SelfRegistrationProperties.class,
        com.rider.onboardingservice.config.DmsProperties.class})
public class OnboardingServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(OnboardingServiceApplication.class, args);
    }
}

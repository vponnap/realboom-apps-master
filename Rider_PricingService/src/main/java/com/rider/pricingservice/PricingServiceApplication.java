package com.rider.pricingservice;

import com.rider.pricingservice.security.JwtProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

// FareQuoteProperties is already @Component + @ConfigurationProperties (like the
// monolith's version), so it registers itself — only JwtProperties (a plain record with
// no @Component) needs to be listed here explicitly.
@SpringBootApplication
@EnableConfigurationProperties(JwtProperties.class)
public class PricingServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(PricingServiceApplication.class, args);
    }
}

package com.railcab.uam;

import com.railcab.uam.config.UamProperties;
import com.railcab.uam.organization.PlatformOrganizationProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableConfigurationProperties({UamProperties.class, PlatformOrganizationProperties.class,
        com.railcab.uam.selfregister.SelfRegisterProperties.class})
@EnableAsync
public class RailCabUamApplication {
    public static void main(String[] args) {
        SpringApplication.run(RailCabUamApplication.class, args);
    }
}

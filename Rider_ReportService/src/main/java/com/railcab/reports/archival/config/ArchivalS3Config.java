package com.railcab.reports.archival.config;

import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.AmazonS3ClientBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ArchivalS3Config {

    @Bean(name = "archivalS3Client")
    public AmazonS3 archivalS3Client(@Value("${file.s3.region}") String region) {
        return AmazonS3ClientBuilder.standard()
                .withRegion(region)
                .build();
    }
}

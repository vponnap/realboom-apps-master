package com.rider.admin.shared.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.aws")
public class AwsProperties {
    private String accessKey;
    private String secretKey;
    private String region = "ap-south-1";
    private String s3BucketKyc = "rider-kyc-docs";
    private String s3BucketInvoices = "rider-invoices";
}

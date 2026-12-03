package com.matrimonial.api.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class UserSessionResponse {
    private String id;
    private String device;
    private String browser;
    private String ipAddress;
    private Instant createdAt;
    private Instant lastActiveAt;
    private boolean current;
    private boolean revoked;
}

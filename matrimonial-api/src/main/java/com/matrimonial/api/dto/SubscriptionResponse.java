package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class SubscriptionResponse {
    private String id;
    private String planId;
    private String planName;
    private Instant startedAt;
    private Instant expiresAt;
    private DomainEnums.SubscriptionStatus status;
}

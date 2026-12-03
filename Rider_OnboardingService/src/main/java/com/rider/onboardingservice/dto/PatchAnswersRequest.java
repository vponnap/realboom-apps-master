package com.rider.onboardingservice.dto;

import lombok.Data;

import java.util.Map;

@Data
public class PatchAnswersRequest {
    private Map<String, Object> answers;
}

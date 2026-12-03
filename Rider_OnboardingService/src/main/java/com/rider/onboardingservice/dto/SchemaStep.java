package com.rider.onboardingservice.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
public class SchemaStep {
    private String key;
    private String title;
    private List<SchemaField> fields = new ArrayList<>();
}

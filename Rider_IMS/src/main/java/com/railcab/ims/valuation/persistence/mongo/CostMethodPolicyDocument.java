package com.railcab.ims.valuation.persistence.mongo;

import java.util.HashMap;
import java.util.Map;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.enums.ImsEnums.CostMethod;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.valuation.CostMethodPolicy}.
 * Mapped to/from the domain class by {@code CostMethodPolicyMongoRepositoryAdapter}.
 */
@Document(collection = "cost_method_policies")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CostMethodPolicyDocument {

    @Id
    private String legalEntityId;

    private CostMethod defaultMethod;

    @Builder.Default
    private Map<String, CostMethod> itemOverrides = new HashMap<>();

    private int version;
}

package com.matrimonial.api.dto;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.DomainEnums;
import lombok.Builder;
import lombok.Data;


@Data
@Builder
public class CreditPackResponse {
    private String id;
    private String name;
    private DomainEnums.CreditType creditType;
    private int creditAmount;
    private Money price;
    private boolean active;
}

package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class CreditBalanceResponse {
    private DomainEnums.CreditType creditType;
    private int balance;
}

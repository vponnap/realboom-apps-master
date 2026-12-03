package com.matrimonial.api.dto.franchise;

import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.JobSector;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** What an agent fills in for a customer beyond the ordinary profile. Every field is optional; a field left out is cleared. */
public record FranchiseBiodataRequest(
        @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal landAcres,
        @Size(max = 500) String landDetails,
        @Size(max = 500) String propertyDetails,
        @Size(max = 200) String employer,
        JobSector jobSector,
        @Size(max = 200) String jobLocation,
        @Size(max = 200) String fatherName,
        @Size(max = 200) String fatherOccupation,
        @Size(max = 200) String motherName,
        @Size(max = 200) String motherOccupation,
        @Size(max = 500) String siblings,
        @Size(max = 200) String nativePlace,
        @Size(max = 500) String relatives,
        @Size(max = 1000) String expectations,
        @Size(max = 20) String birthTime,
        @Size(max = 200) String birthPlace,
        @Size(max = 100) String horoscopeDocumentId) {
}

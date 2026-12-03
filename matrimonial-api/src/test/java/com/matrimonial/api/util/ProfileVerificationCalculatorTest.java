package com.matrimonial.api.util;

import com.matrimonial.api.domain.DomainEnums;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ProfileVerificationCalculatorTest {

    @Test
    void unverifiedWhenNeitherFlagIsTrue() {
        assertThat(ProfileVerificationCalculator.level(false, false))
                .isEqualTo(DomainEnums.ProfileVerificationLevel.UNVERIFIED);
    }

    @Test
    void partiallyVerifiedWhenOnlyOneFlagIsTrue() {
        assertThat(ProfileVerificationCalculator.level(true, false))
                .isEqualTo(DomainEnums.ProfileVerificationLevel.PARTIALLY_VERIFIED);
        assertThat(ProfileVerificationCalculator.level(false, true))
                .isEqualTo(DomainEnums.ProfileVerificationLevel.PARTIALLY_VERIFIED);
    }

    @Test
    void fullyVerifiedWhenEmailAndPhotoAreVerifiedWhateverTheMobileNumber() {
        assertThat(ProfileVerificationCalculator.level(true, true))
                .isEqualTo(DomainEnums.ProfileVerificationLevel.FULLY_VERIFIED);
    }
}

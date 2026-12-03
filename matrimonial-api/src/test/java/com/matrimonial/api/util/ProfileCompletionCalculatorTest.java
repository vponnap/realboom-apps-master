package com.matrimonial.api.util;


import java.math.BigDecimal;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ProfileCompletionCalculatorTest {

    private Profile.ProfileBuilder minimalProfile() {
        return Profile.builder()
                .fullName("Alice")
                .gender(DomainEnums.Gender.FEMALE)
                .dateOfBirth(LocalDate.now().minusYears(25))
                .maritalStatus(DomainEnums.MaritalStatus.NEVER_MARRIED)
                .photoIds(List.of());
    }

    @Test
    void freshProfileWithOnlyRequiredFieldsHasNonzeroBaseline() {
        Profile profile = minimalProfile().build();

        int percentage = ProfileCompletionCalculator.percentage(profile);

        assertThat(percentage).isGreaterThan(0).isLessThan(100);
    }

    @Test
    void fullyFilledProfileIsOneHundredPercent() {
        Profile profile = minimalProfile()
                .heightCm(170)
                .community("Community")
                .religion("Religion")
                .motherTongue("Telugu")
                .education("B.Tech")
                .profession("Engineer")
                .annualIncome(new BigDecimal("1000000"))
                .country("India")
                .state("Telangana")
                .city("Hyderabad")
                .aboutMe("Hello")
                .diet(DomainEnums.Diet.VEGETARIAN)
                .gothram("Bharadwaja")
                .nakshatra("Ashwini")
                .bodyType(DomainEnums.BodyType.ATHLETIC)
                .familyType(DomainEnums.FamilyType.NUCLEAR)
                .familyValues(DomainEnums.FamilyValues.MODERATE)
                .createdBy(DomainEnums.ProfileCreatedBy.SELF)
                .photoIds(List.of("photo-1"))
                .build();

        assertThat(ProfileCompletionCalculator.percentage(profile)).isEqualTo(100);
    }

    @Test
    void blankStringFieldsCountAsNotFilled() {
        Profile blankOnly = minimalProfile().city("   ").build();
        Profile notFilled = minimalProfile().build();

        assertThat(ProfileCompletionCalculator.percentage(blankOnly))
                .isEqualTo(ProfileCompletionCalculator.percentage(notFilled));
    }

    @Test
    void addingAnOptionalFieldIncreasesPercentage() {
        Profile before = minimalProfile().build();
        Profile after = minimalProfile().aboutMe("Getting to know myself").build();

        assertThat(ProfileCompletionCalculator.percentage(after))
                .isGreaterThan(ProfileCompletionCalculator.percentage(before));
    }

    @Test
    void emptyPhotoListDoesNotCountAsAPhoto() {
        Profile withPhoto = minimalProfile().photoIds(List.of("photo-1")).build();
        Profile withoutPhoto = minimalProfile().photoIds(List.of()).build();

        assertThat(ProfileCompletionCalculator.percentage(withPhoto))
                .isGreaterThan(ProfileCompletionCalculator.percentage(withoutPhoto));
    }
}

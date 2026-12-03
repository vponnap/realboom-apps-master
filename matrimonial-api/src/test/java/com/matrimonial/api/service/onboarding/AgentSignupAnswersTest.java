package com.matrimonial.api.service.onboarding;



import com.matrimonial.api.util.Money;
import java.math.BigDecimal;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.dto.CreateProfileRequest;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The form answers rebuilt from the agent's request use the form's keys, ISO dates and choice codes, and skip blanks. */
class AgentSignupAnswersTest {

    @Test
    void accountAndProfileAnswersUseTheFormKeys() {
        CreateProfileRequest profile = new CreateProfileRequest();
        profile.setFullName("Asha Rao");
        profile.setMaritalStatus(DomainEnums.MaritalStatus.NEVER_MARRIED);
        profile.setDateOfBirth(LocalDate.of(1995, 4, 12));
        profile.setHeightCm(160);
        profile.setAnnualIncome(Money.of(new BigDecimal("1200000"), "INR"));
        profile.setReligion("");

        Map<String, Object> answers = AgentSignupAnswers.of("asha@example.com", "+919876543210", profile);

        assertThat(answers).containsEntry("email", "asha@example.com").containsEntry("mobile", "+919876543210")
                .containsEntry("fullName", "Asha Rao").containsEntry("maritalStatus", "NEVER_MARRIED")
                .containsEntry("dateOfBirth", "1995-04-12")
                .doesNotContainKeys("religion", "gender", "city");
        assertThat(((Number) answers.get("heightCm")).intValue()).isEqualTo(160);
        assertThat(((Number) ((Map<?, ?>) answers.get("annualIncome")).get("value")).longValue()).isEqualTo(1_200_000L);
        assertThat(((Map<?, ?>) answers.get("annualIncome")).get("code")).isEqualTo("INR");
    }

    @Test
    void missingPartsAreLeftOut() {
        assertThat(AgentSignupAnswers.of(" ", null, null)).isEmpty();
        assertThat(AgentSignupAnswers.of("a@example.com", "", null)).containsOnlyKeys("email");
    }
}

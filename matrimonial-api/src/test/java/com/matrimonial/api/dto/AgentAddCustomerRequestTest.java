package com.matrimonial.api.dto;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The agent's add-customer request takes a phone number of any country and only the offline payment modes. */
class AgentAddCustomerRequestTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private boolean mobileIsValid(String mobile) {
        AgentAddCustomerRequest request = new AgentAddCustomerRequest();
        request.setMobile(mobile);
        return validator.validateProperty(request, "mobile").isEmpty();
    }

    @Test
    void acceptsBareIndianAndInternationalNumbers() {
        assertThat(mobileIsValid("9876543210")).isTrue();
        assertThat(mobileIsValid("+91 98765 43210")).isTrue();
        assertThat(mobileIsValid("+1 415 555 2671")).isTrue();
        assertThat(mobileIsValid("+44 7911 123456")).isTrue();
    }

    @Test
    void refusesBlankAndNonsense() {
        assertThat(mobileIsValid("")).isFalse();
        assertThat(mobileIsValid(null)).isFalse();
        assertThat(mobileIsValid("12345")).isFalse();
        assertThat(mobileIsValid("not a number")).isFalse();
    }

    @Test
    void anUnknownPaymentModeIsRejectedWhenReadNeverTurnedIntoOther() {
        ObjectMapper mapper = new ObjectMapper();
        assertThatThrownBy(() -> mapper.readValue("{\"paymentMode\":\"CARD\"}", AgentAddCustomerRequest.class))
                .isInstanceOf(JsonMappingException.class);
    }

    @Test
    void readsTheOfflineModes() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        for (DomainEnums.OfflinePaymentMode mode : DomainEnums.OfflinePaymentMode.values()) {
            assertThat(mapper.readValue("{\"paymentMode\":\"" + mode + "\"}", AgentAddCustomerRequest.class).getPaymentMode())
                    .isEqualTo(mode);
        }
    }
}

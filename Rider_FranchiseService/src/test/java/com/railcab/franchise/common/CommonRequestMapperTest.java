package com.railcab.franchise.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.validation.Validation;
import jakarta.validation.constraints.NotBlank;

/** The envelope's payload becomes the endpoint's request type; a payload that does not fit is refused in plain words, never with Java names. */
class CommonRequestMapperTest {

    record Item(Integer quantity) {
    }

    record Body(@NotBlank String name, BigDecimal amount, List<Item> items) {
    }

    private final CommonRequestMapper mapper = new CommonRequestMapper(
            new ObjectMapper().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES),
            Validation.buildDefaultValidatorFactory().getValidator());

    private static CommonRequestObject envelope(Object payload) {
        CommonRequestObject request = new CommonRequestObject();
        request.setRequestObject(payload);
        return request;
    }

    private static void assertNoJavaNames(Throwable thrown) {
        assertThat(thrown.getMessage()).doesNotContain("com.railcab").doesNotContain("class ").doesNotContain("known properties")
                .doesNotContain("CommonRequestMapperTest").doesNotContain("$");
    }

    @Test
    void aFittingPayloadBecomesTheRequestType() {
        Body body = mapper.requireRequestObject(envelope(Map.of("name", "Ravi", "amount", "12.50", "items", List.of(Map.of("quantity", 2)))), Body.class);

        assertThat(body.name()).isEqualTo("Ravi");
        assertThat(body.amount()).isEqualByComparingTo("12.50");
        assertThat(body.items()).containsExactly(new Item(2));
    }

    @Test
    void anUnknownFieldIsNamedWithoutTheClassOrTheListOfKnownFields() {
        assertThatThrownBy(() -> mapper.requireRequestObject(envelope(Map.of("name", "Ravi", "bogus", 1)), Body.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown field: bogus")
                .satisfies(CommonRequestMapperTest::assertNoJavaNames);
    }

    @Test
    void aValueOfTheWrongTypeNamesTheFieldNotTheClass() {
        assertThatThrownBy(() -> mapper.requireRequestObject(envelope(Map.of("name", "Ravi", "amount", "twelve")), Body.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid value for field: amount")
                .satisfies(CommonRequestMapperTest::assertNoJavaNames);
    }

    @Test
    void aNestedFieldShowsItsPathWithTheListPosition() {
        assertThatThrownBy(() -> mapper.requireRequestObject(envelope(Map.of("name", "Ravi", "items", List.of(Map.of("quantity", "many")))), Body.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid value for field: items.[0].quantity")
                .satisfies(CommonRequestMapperTest::assertNoJavaNames);
    }

    @Test
    void aPayloadThatIsNotAnObjectGetsTheGeneralText() {
        assertThatThrownBy(() -> mapper.requireRequestObject(envelope("just text"), Body.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(CommonConstants.MALFORMED_INPUT_MESSAGE)
                .satisfies(CommonRequestMapperTest::assertNoJavaNames);
    }

    @Test
    void aMissingPayloadIsRefused() {
        assertThatThrownBy(() -> mapper.requireRequestObject(null, Body.class)).isInstanceOf(IllegalArgumentException.class).hasMessage("requestObject is required");
        assertThatThrownBy(() -> mapper.requireRequestObject(envelope(null), Body.class)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aPayloadThatFitsButBreaksTheRulesIsAValidationError() {
        assertThatThrownBy(() -> mapper.requireRequestObject(envelope(Map.of("name", " ")), Body.class))
                .isInstanceOf(RequestValidationException.class);
    }
}

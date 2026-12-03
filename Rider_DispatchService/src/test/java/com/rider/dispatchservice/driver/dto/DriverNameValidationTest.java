package com.rider.dispatchservice.driver.dto;

import com.rider.dispatchservice.driver.DriverValidationConstants;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** The full-name rule (no digits; letters of any script, combining marks, space . ' ’ -) on every request that carries one. */
class DriverNameValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    private static Set<ConstraintViolation<UpsertDriverRequest>> driverName(String name) {
        UpsertDriverRequest request = new UpsertDriverRequest();
        request.setName(name);
        return validator.validateProperty(request, "name");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Ravi Kumar", "A. R. Rahman", "D'Souza", "O’Brien", "Mary-Jane", "Ra",
            "राजेश कुमार",           // Devanagari, with vowel signs (combining marks)
            "முருகன்",                                // Tamil, with vowel signs and virama
            "వెంకట్",                                      // Telugu
            "محمد علي",                               // Arabic
            "  Ravi  "                                                                     // trimmed before checking
    })
    void lettersOfAnyScriptAndPunctuationAreAccepted(String name) {
        assertThat(driverName(name)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Ravi 2", "R4vi", "123", "Ravi_Kumar", "Ravi@Kumar", "-Ravi", ".Ravi", "'Ravi", "१२"})
    void digitsSymbolsAndALeadingNonLetterAreRejected(String name) {
        assertThat(driverName(name)).extracting(ConstraintViolation::getMessage)
                .contains(DriverValidationConstants.PERSON_NAME_MESSAGE);
    }

    @Test
    void lengthIsCheckedAfterTrimming() {
        assertThat(driverName(" R ")).extracting(ConstraintViolation::getMessage)
                .contains(DriverValidationConstants.DRIVER_NAME_LENGTH_MESSAGE);
        assertThat(driverName("A".repeat(80))).isEmpty();
        assertThat(driverName("A".repeat(81))).extracting(ConstraintViolation::getMessage)
                .contains(DriverValidationConstants.DRIVER_NAME_LENGTH_MESSAGE);
        assertThat(driverName("   ")).isNotEmpty();
    }

    @Test
    void adminUpsertNameIsOptionalButFollowsTheSameRuleWhenGiven() {
        AdminUpsertDriverRequest request = new AdminUpsertDriverRequest();
        assertThat(validator.validateProperty(request, "name")).isEmpty();
        request.setName("Ravi 007");
        assertThat(validator.validateProperty(request, "name")).extracting(ConstraintViolation::getMessage)
                .contains(DriverValidationConstants.PERSON_NAME_MESSAGE);
        request.setName("रवि");
        assertThat(validator.validateProperty(request, "name")).isEmpty();
    }

    @Test
    void payoutAccountFieldsAreNormalisedAndValidated() {
        PayoutAccountRequest request = new PayoutAccountRequest();
        request.setAccountHolderName("  Ravi Kumar ");
        request.setAccountNumber(" 123456789012 ");
        request.setIfscCode(" hdfc0001234 ");
        request.setBankName("  ");
        assertThat(validator.validate(request)).isEmpty();
        assertThat(request.getAccountHolderName()).isEqualTo("Ravi Kumar");
        assertThat(request.getIfscCode()).isEqualTo("HDFC0001234");
        assertThat(request.getBankName()).isNull();
        assertThat(request.toString()).doesNotContain("123456789012");

        request.setAccountHolderName("Ravi 1");
        request.setAccountNumber("12345678");
        request.setIfscCode("HDFC1001234");
        request.setBankName("B".repeat(101));
        assertThat(validator.validate(request)).extracting(ConstraintViolation::getMessage).containsExactlyInAnyOrder(
                DriverValidationConstants.PERSON_NAME_MESSAGE,
                DriverValidationConstants.ACCOUNT_NUMBER_MESSAGE,
                DriverValidationConstants.IFSC_MESSAGE,
                DriverValidationConstants.BANK_NAME_LENGTH_MESSAGE);

        request.setAccountHolderName("Ra");
        assertThat(validator.validateProperty(request, "accountHolderName")).extracting(ConstraintViolation::getMessage)
                .containsExactly(DriverValidationConstants.ACCOUNT_HOLDER_NAME_LENGTH_MESSAGE);
        request.setAccountNumber("1234567890123456789");
        assertThat(validator.validateProperty(request, "accountNumber")).isNotEmpty();
    }

    @Test
    void anInvalidNestedPayoutAccountFailsTheDriverRequest() {
        UpsertDriverRequest request = new UpsertDriverRequest();
        request.setName("Ravi");
        request.setPhoneNumber("+919876543210");
        PayoutAccountRequest account = new PayoutAccountRequest();
        account.setAccountHolderName("Ravi");
        account.setAccountNumber("abc");
        account.setIfscCode("HDFC0001234");
        request.setPayoutAccount(account);
        assertThat(validator.validate(request)).extracting(v -> v.getPropertyPath().toString())
                .containsExactly("payoutAccount.accountNumber");
    }
}

package com.rider.dispatchservice.driver.dto;

import com.rider.dispatchservice.driver.DriverValidationConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AccessLevel;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.util.Locale;

/**
 * Body of {@code PUT /api/v1/dispatch/drivers/{driverId}/payout-account}, and the optional {@code payoutAccount} of a
 * driver registration. Text values are trimmed, the IFSC code upper-cased and the UPI id lower-cased before
 * validation.
 */
@Data
public class PayoutAccountRequest {

    @NotBlank
    @Size(min = DriverValidationConstants.ACCOUNT_HOLDER_NAME_MIN_LENGTH,
            max = DriverValidationConstants.ACCOUNT_HOLDER_NAME_MAX_LENGTH,
            message = DriverValidationConstants.ACCOUNT_HOLDER_NAME_LENGTH_MESSAGE)
    @Pattern(regexp = DriverValidationConstants.PERSON_NAME_PATTERN,
            message = DriverValidationConstants.PERSON_NAME_MESSAGE)
    private String accountHolderName;

    /**
     * Required for a new account. May be omitted when the driver already has one, to keep the stored number: the app
     * only ever sees it masked, so it can change the other fields (the UPI id, say) without the driver re-typing it.
     */
    @Pattern(regexp = DriverValidationConstants.ACCOUNT_NUMBER_PATTERN,
            message = DriverValidationConstants.ACCOUNT_NUMBER_MESSAGE)
    private String accountNumber;

    @NotBlank
    @Pattern(regexp = DriverValidationConstants.IFSC_PATTERN, message = DriverValidationConstants.IFSC_MESSAGE)
    private String ifscCode;

    @Size(max = DriverValidationConstants.BANK_NAME_MAX_LENGTH,
            message = DriverValidationConstants.BANK_NAME_LENGTH_MESSAGE)
    private String bankName;

    /**
     * The driver's own UPI id, shown to riders as a QR code to pay a cash fare. Absent from the body: the stored one is
     * kept (older clients and the payout form never wipe it); null or blank: cleared; otherwise replaced.
     */
    @Size(max = DriverValidationConstants.UPI_ID_MAX_LENGTH, message = DriverValidationConstants.UPI_ID_LENGTH_MESSAGE)
    @Pattern(regexp = DriverValidationConstants.UPI_ID_PATTERN, message = DriverValidationConstants.UPI_ID_MESSAGE)
    private String upiId;

    /** Whether the body carried {@code upiId} at all (set by {@link #setUpiId}); never read from or written to JSON. */
    @JsonIgnore
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private boolean upiIdProvided;

    public void setAccountHolderName(String value) {
        this.accountHolderName = value == null ? null : value.trim();
    }

    public void setAccountNumber(String value) {
        this.accountNumber = value == null ? null : value.trim();
    }

    public void setIfscCode(String value) {
        this.ifscCode = value == null ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    public void setBankName(String value) {
        String trimmed = value == null ? null : value.trim();
        this.bankName = trimmed == null || trimmed.isEmpty() ? null : trimmed;
    }

    public void setUpiId(String value) {
        this.upiIdProvided = true;
        String trimmed = value == null ? null : value.trim();
        this.upiId = trimmed == null || trimmed.isEmpty() ? null : trimmed.toLowerCase(Locale.ROOT);
    }

    /** True when the body carried {@code upiId} (even null or blank), false when it left it out. */
    public boolean upiIdProvided() {
        return upiIdProvided;
    }

    /** Never prints the account number or the UPI id. */
    @Override
    public String toString() {
        return "PayoutAccountRequest(ifscCode=" + ifscCode + ", bankName=" + bankName + ")";
    }
}

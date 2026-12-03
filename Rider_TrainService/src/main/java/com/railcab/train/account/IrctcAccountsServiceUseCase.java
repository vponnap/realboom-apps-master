package com.railcab.train.account;

import com.railcab.train.account.dto.IrctcAccountItem;
import com.railcab.train.account.dto.IrctcAccountUpdated;
import com.railcab.train.account.dto.IrctcForgotRequest;
import com.railcab.train.account.dto.IrctcOtpVerifyRequest;
import com.railcab.train.account.dto.IrctcRegisterRequest;
import com.railcab.train.account.dto.LinkIrctcAccountRequest;
import com.railcab.train.account.dto.PatchIrctcAccountRequest;

import java.util.List;
import java.util.Map;

/**
 * IRCTC account linking and the IRCTC registration / OTP helpers behind it. Every operation that
 * touches a stored account takes the caller's user id and only ever sees that user's rows.
 */
public interface IrctcAccountsServiceUseCase {

    /**
     * Checks whether an IRCTC id is valid and active.
     *
     * @param input the IRCTC id
     * @return the status details
     */
    ValidateOutput validate(ValidateInput input);

    /**
     * Lists the caller's linked accounts, primary first.
     *
     * @param input the caller
     * @return the accounts
     */
    ListOutput list(ListInput input);

    /**
     * Links an IRCTC login to the caller. Requires a prior successful OTP verification of that login by
     * the caller (consumed here), and that no other active account holds the login.
     *
     * @param input the caller and request
     * @return the linked account
     */
    AccountOutput link(LinkInput input);

    /**
     * Updates the caller's account (primary flag, or a new login with the same OTP proof as linking).
     *
     * @param input the caller, account id and request
     * @return the updated account
     */
    PatchOutput patch(PatchInput input);

    /**
     * Unlinks (soft-deletes) the caller's account.
     *
     * @param input the caller and account id
     * @return the id removed
     */
    DeleteOutput delete(DeleteInput input);

    /**
     * Registers a new IRCTC user (IRCTC service 7.1).
     *
     * @param input the caller and registration details
     * @return IRCTC's answer
     */
    ProxyOutput register(RegisterInput input);

    /**
     * IRCTC PIN code details (7.2).
     *
     * @param input pin and optional city
     * @return IRCTC's answer
     */
    ProxyOutput pinDetails(PinInput input);

    /**
     * IRCTC country list (7.3).
     *
     * @return IRCTC's answer
     */
    ProxyOutput countryList();

    /**
     * Has IRCTC send its OTP to the owner of a login (7.5). Rate limited per caller.
     *
     * @param input caller, OTP type and login
     * @return IRCTC's answer
     */
    ProxyOutput otpSend(OtpSendInput input);

    /**
     * Verifies the OTP IRCTC sent (7.6). On success the caller is recorded as having proved ownership of
     * the login, which lets them link it. Rate limited per caller.
     *
     * @param input caller, OTP type and codes
     * @return IRCTC's answer
     */
    ProxyOutput otpVerify(OtpVerifyInput input);

    /**
     * IRCTC user availability check (7.7).
     *
     * @param input the query values
     * @return IRCTC's answer
     */
    ProxyOutput checkAvailability(AvailabilityInput input);

    /**
     * IRCTC forgot password / user details (7.8).
     *
     * @param input request type and details
     * @return IRCTC's answer
     */
    ProxyOutput forgot(ForgotInput input);

    /** Input of {@link #validate}. @param irctcUserId the IRCTC id to check */
    record ValidateInput(String irctcUserId) {
    }

    /** Output of {@link #validate}. @param result status fields */
    record ValidateOutput(Map<String, Object> result) {
    }

    /** Input of {@link #list}. @param userId the caller */
    record ListInput(String userId) {
    }

    /** Output of {@link #list}. @param accounts the accounts */
    record ListOutput(List<IrctcAccountItem> accounts) {
    }

    /** Input of {@link #link}. @param userId the caller @param request the request */
    record LinkInput(String userId, LinkIrctcAccountRequest request) {
    }

    /** Output of {@link #link}. @param account the account */
    record AccountOutput(IrctcAccountItem account) {
    }

    /** Input of {@link #patch}. @param userId the caller @param accountId the account @param request the request */
    record PatchInput(String userId, Long accountId, PatchIrctcAccountRequest request) {
    }

    /** Output of {@link #patch}. @param account the account */
    record PatchOutput(IrctcAccountUpdated account) {
    }

    /** Input of {@link #delete}. @param userId the caller @param accountId the account */
    record DeleteInput(String userId, Long accountId) {
    }

    /** Output of {@link #delete}. @param id the removed id */
    record DeleteOutput(Long id) {
    }

    /** Input of {@link #register}. @param userId the caller @param request registration details */
    record RegisterInput(String userId, IrctcRegisterRequest request) {
    }

    /** Input of {@link #pinDetails}. @param pin the PIN code @param city optional city */
    record PinInput(String pin, String city) {
    }

    /** Input of {@link #otpSend}. @param userId the caller @param otpType B, E or M @param irctcUserLogin the login */
    record OtpSendInput(String userId, String otpType, String irctcUserLogin) {
    }

    /** Input of {@link #otpVerify}. @param userId the caller @param otpType B, E or M @param request login and codes */
    record OtpVerifyInput(String userId, String otpType, IrctcOtpVerifyRequest request) {
    }

    /**
     * Input of {@link #checkAvailability}.
     *
     * @param userid    IRCTC user id
     * @param email     e-mail
     * @param mobile    mobile
     * @param userpan   user PAN
     * @param agentpan  agent PAN
     * @param certid    certificate id
     */
    record AvailabilityInput(String userid, String email, String mobile, String userpan, String agentpan, String certid) {
    }

    /** Input of {@link #forgot}. @param requestType P or U @param request details */
    record ForgotInput(String requestType, IrctcForgotRequest request) {
    }

    /**
     * An IRCTC answer passed through to the app.
     *
     * @param message IRCTC's status text
     * @param data    IRCTC's body with {@code status: 1} merged in
     */
    record ProxyOutput(String message, Map<String, Object> data) {
    }
}

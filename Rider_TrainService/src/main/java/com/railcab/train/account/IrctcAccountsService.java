package com.railcab.train.account;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.account.dto.IrctcAccountItem;
import com.railcab.train.account.dto.IrctcAccountUpdated;
import com.railcab.train.account.dto.IrctcForgotRequest;
import com.railcab.train.account.dto.IrctcOtpVerifyRequest;
import com.railcab.train.account.dto.LinkIrctcAccountRequest;
import com.railcab.train.account.dto.PatchIrctcAccountRequest;
import com.railcab.train.account.persistence.IrctcAccount;
import com.railcab.train.account.repository.IrctcAccountRepository;
import com.railcab.train.common.TrainException;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Ports Aditya's IRCTC account screens. Differences that matter: a login can only be linked after the
 * caller verified IRCTC's own OTP for it (kept in Redis, consumed on link); a login can be linked by one
 * active account globally; OTPs travel in a POST body and are rate limited per user; IRCTC URLs come
 * from configuration; no IRCTC login, OTP or personal data is logged in clear. IRCTC is never called
 * inside a database transaction (see {@link IrctcAccountWriter}).
 */
@Service
public class IrctcAccountsService implements IrctcAccountsServiceUseCase {
    private static final Logger log = LoggerFactory.getLogger(IrctcAccountsService.class);
    private static final Pattern PIN = Pattern.compile(IrctcAccountConstants.PIN_PATTERN);

    private final IrctcAccountRepository accounts;
    private final IrctcAccountWriter writer;
    private final IrctcUserStatusChecker statusChecker;
    private final IrctcClient irctc;
    private final IrctcLinkVerificationStore verification;
    private final IrctcOtpRateLimiter otpRateLimiter;
    private final ObjectMapper objectMapper;

    /**
     * Creates the service.
     *
     * @param accounts       account port
     * @param writer         transactional DB writes
     * @param statusChecker  IRCTC login status lookup
     * @param irctc          IRCTC transport
     * @param verification   OTP ownership proof store
     * @param otpRateLimiter OTP rate limiter
     * @param objectMapper   JSON mapper
     */
    public IrctcAccountsService(IrctcAccountRepository accounts, IrctcAccountWriter writer,
                                IrctcUserStatusChecker statusChecker, IrctcClient irctc,
                                IrctcLinkVerificationStore verification, IrctcOtpRateLimiter otpRateLimiter,
                                ObjectMapper objectMapper) {
        this.accounts = accounts;
        this.writer = writer;
        this.statusChecker = statusChecker;
        this.irctc = irctc;
        this.verification = verification;
        this.otpRateLimiter = otpRateLimiter;
        this.objectMapper = objectMapper;
    }

    @Override
    public ValidateOutput validate(ValidateInput input) {
        String id = input.irctcUserId() == null ? "" : input.irctcUserId().trim();
        if (id.isEmpty()) {
            throw new TrainException("userId query param is required");
        }
        IrctcUserStatusChecker.IrctcUserStatus status = statusChecker.check(id);
        if (!status.ok()) {
            throw new TrainException("IRCTC profile service unavailable", HttpStatus.BAD_GATEWAY);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("valid", status.valid());
        result.put("enabled", status.enabled());
        result.put("verified", status.verified());
        result.put("mobileVerified", status.mobileVerified());
        result.put("emailVerified", status.emailVerified());
        result.put("status", status.valid() ? IrctcAccountConstants.STATUS_ACTIVE : "INACTIVE");
        result.put("irctcUserId", id);
        result.put("raw", toPlain(status.raw()));
        return new ValidateOutput(result);
    }

    @Override
    public ListOutput list(ListInput input) {
        List<IrctcAccountItem> items = accounts
                .findByUserIdExcludingStatus(input.userId(), IrctcAccountConstants.STATUS_DELETED).stream()
                .map(IrctcAccountsService::toItem).toList();
        return new ListOutput(items);
    }

    @Override
    public AccountOutput link(LinkInput input) {
        String userId = input.userId();
        String login = requireLogin(input.request().irctcUserLogin());

        // Proof of ownership first, so an unverified caller learns nothing about who has linked what.
        if (!verification.isVerified(userId, login)) {
            throw new TrainException(IrctcAccountConstants.MSG_VERIFICATION_REQUIRED, HttpStatus.FORBIDDEN);
        }
        if (accounts.findFirstByUserIdExcludingStatus(userId, IrctcAccountConstants.STATUS_DELETED).isPresent()) {
            throw TrainException.conflict(
                    "Only one IRCTC account is allowed per user. Remove your existing account before linking a new one.");
        }
        requireNotLinkedElsewhere(login);
        requireValidAtIrctc(login);

        if (!verification.consume(userId, login)) {
            throw new TrainException(IrctcAccountConstants.MSG_VERIFICATION_REQUIRED, HttpStatus.FORBIDDEN);
        }
        IrctcAccount saved;
        try {
            saved = writer.link(userId, login, Boolean.TRUE.equals(input.request().isPrimary()));
        } catch (DataIntegrityViolationException e) {
            throw TrainException.conflict("This IRCTC account is already linked to another user");
        }
        log.info("[irctc-link] user {} linked account {}", userId, saved.getId());
        return new AccountOutput(toItem(saved));
    }

    @Override
    public PatchOutput patch(PatchInput input) {
        String userId = input.userId();
        PatchIrctcAccountRequest request = input.request();
        IrctcAccount account = accounts.findByIdAndUserIdExcludingStatus(
                        input.accountId(), userId, IrctcAccountConstants.STATUS_DELETED)
                .orElseThrow(() -> TrainException.notFound("IRCTC account not found"));

        String newLogin = null;
        if (request.irctcUserLogin() != null && !request.irctcUserLogin().isBlank()) {
            String candidate = request.irctcUserLogin().trim();
            if (!candidate.equalsIgnoreCase(account.getIrctcUserLogin())) {
                newLogin = candidate;
                if (!verification.isVerified(userId, newLogin)) {
                    throw new TrainException(IrctcAccountConstants.MSG_VERIFICATION_REQUIRED, HttpStatus.FORBIDDEN);
                }
                requireNotLinkedElsewhere(newLogin);
                if (accounts.findByUserIdAndIrctcUserLogin(userId, newLogin).isPresent()) {
                    throw TrainException.conflict("This IRCTC id was linked before. Remove the current account and link it again.");
                }
                requireValidAtIrctc(newLogin);
                if (!verification.consume(userId, newLogin)) {
                    throw new TrainException(IrctcAccountConstants.MSG_VERIFICATION_REQUIRED, HttpStatus.FORBIDDEN);
                }
            }
        }
        IrctcAccount saved;
        try {
            saved = writer.update(userId, input.accountId(), newLogin, request.isPrimary());
        } catch (DataIntegrityViolationException e) {
            throw TrainException.conflict("This IRCTC account is already linked");
        }
        return new PatchOutput(new IrctcAccountUpdated(saved.getId(), saved.getIrctcUserLogin(),
                Boolean.TRUE.equals(saved.getIsPrimary()), saved.getStatus(),
                saved.getUpdatedAt() == null ? null : saved.getUpdatedAt().toString()));
    }

    @Override
    public DeleteOutput delete(DeleteInput input) {
        writer.softDelete(input.userId(), input.accountId());
        return new DeleteOutput(input.accountId());
    }

    @Override
    public ProxyOutput register(RegisterInput input) {
        IrctcResult result = irctc.postResult(irctc.properties().userRegBaseUrl() + IrctcAccountConstants.PATH_REGISTER,
                input.request(), IrctcAccountConstants.IRCTC_TIMEOUT);
        requireReachable(result, "IRCTC registration service unavailable");
        JsonNode data = result.body();
        boolean success = flagTrue(data, "regFlag");
        String message = firstNonBlank(textOrNull(data, "status"), textOrNull(data, "error"),
                IrctcAccountConstants.DEFAULT_IRCTC_ERROR);
        if (!success) {
            throw new TrainException(message);
        }
        log.info("[irctc-register] user {} registered an IRCTC account", input.userId());
        return new ProxyOutput(message, mergeWithStatus(data));
    }

    @Override
    public ProxyOutput pinDetails(PinInput input) {
        if (input.pin() == null || !PIN.matcher(input.pin()).matches()) {
            throw new TrainException("pin must be a 6 digit PIN code");
        }
        String url = irctc.properties().userRegBaseUrl() + IrctcAccountConstants.PATH_PIN + input.pin();
        return passthrough(irctc.getResult(url, queryParams("city", input.city()), IrctcAccountConstants.IRCTC_TIMEOUT));
    }

    @Override
    public ProxyOutput countryList() {
        String url = irctc.properties().userRegBaseUrl() + IrctcAccountConstants.PATH_COUNTRY;
        return passthrough(irctc.getResult(url, null, IrctcAccountConstants.IRCTC_TIMEOUT));
    }

    @Override
    public ProxyOutput otpSend(OtpSendInput input) {
        requireOtpType(input.otpType());
        String login = requireLogin(input.irctcUserLogin());
        otpRateLimiter.acquire(IrctcAccountConstants.OP_OTP_SEND, input.userId());
        String url = irctc.properties().profileBaseUrl() + IrctcAccountConstants.PATH_OTP_SEND + encode(login) + "/" + input.otpType();
        log.info("[irctc-otp] user {} requested an OTP, type {}", input.userId(), input.otpType());
        return passthrough(irctc.getResult(url, null, IrctcAccountConstants.IRCTC_TIMEOUT));
    }

    @Override
    public ProxyOutput otpVerify(OtpVerifyInput input) {
        requireOtpType(input.otpType());
        IrctcOtpVerifyRequest request = input.request();
        String login = requireLogin(request.irctcUserLogin());
        boolean needEmail = "B".equals(input.otpType()) || "E".equals(input.otpType());
        boolean needSms = "B".equals(input.otpType()) || "M".equals(input.otpType());
        if ((needEmail && isBlank(request.emailCode())) || (needSms && isBlank(request.smsCode()))) {
            throw new TrainException("The OTP(s) for the chosen otp type are required");
        }
        otpRateLimiter.acquire(IrctcAccountConstants.OP_OTP_VERIFY, input.userId());

        Map<String, String> params = new LinkedHashMap<>();
        if (needEmail) {
            params.put("emailCode", request.emailCode());
        }
        if (needSms) {
            params.put("smsCode", request.smsCode());
        }
        String url = irctc.properties().profileBaseUrl() + IrctcAccountConstants.PATH_OTP_VERIFY + encode(login) + "/" + input.otpType();
        IrctcResult result = irctc.getResult(url, params, IrctcAccountConstants.IRCTC_TIMEOUT);
        requireReachable(result, "IRCTC OTP verification service unavailable");
        JsonNode data = result.body();
        String message = firstNonBlank(textOrNull(data, "status"), textOrNull(data, "error"),
                IrctcAccountConstants.DEFAULT_IRCTC_ERROR);
        if (!flagTrue(data, "updateFlag")) {
            log.info("[irctc-otp] user {} OTP verification rejected by IRCTC", input.userId());
            throw new TrainException(message);
        }
        verification.markVerified(input.userId(), login);
        log.info("[irctc-otp] user {} verified an IRCTC login", input.userId());
        return new ProxyOutput(message, mergeWithStatus(data));
    }

    @Override
    public ProxyOutput checkAvailability(AvailabilityInput input) {
        Map<String, String> params = new LinkedHashMap<>();
        putIfPresent(params, "userid", input.userid());
        putIfPresent(params, "email", input.email());
        putIfPresent(params, "mobile", input.mobile());
        putIfPresent(params, "userpan", input.userpan());
        putIfPresent(params, "agentpan", input.agentpan());
        putIfPresent(params, "certid", input.certid());
        String url = irctc.properties().authBaseUrl() + IrctcAccountConstants.PATH_CHECK_AVAILABILITY;
        return passthrough(irctc.getResult(url, params, IrctcAccountConstants.IRCTC_TIMEOUT));
    }

    @Override
    public ProxyOutput forgot(ForgotInput input) {
        if (!IrctcAccountConstants.FORGOT_TYPES.contains(input.requestType())) {
            throw new TrainException("requestType must be P (password) or U (user details)");
        }
        IrctcForgotRequest request = input.request();
        Map<String, String> params = new LinkedHashMap<>();
        putIfPresent(params, "userLoginId", request.userLoginId());
        putIfPresent(params, "email", request.email());
        putIfPresent(params, "mobile", request.mobile());
        putIfPresent(params, "otpType", request.otpType());
        putIfPresent(params, "dob", request.dob());
        String url = irctc.properties().profileBaseUrl() + IrctcAccountConstants.PATH_FORGOT + input.requestType();
        return passthrough(irctc.getResult(url, params, IrctcAccountConstants.IRCTC_TIMEOUT));
    }

    // ---- helpers -------------------------------------------------------------------------------

    private void requireNotLinkedElsewhere(String login) {
        if (accounts.findLinkedByIrctcUserLogin(login, IrctcAccountConstants.STATUS_DELETED).isPresent()) {
            throw TrainException.conflict("This IRCTC account is already linked");
        }
    }

    private void requireValidAtIrctc(String login) {
        IrctcUserStatusChecker.IrctcUserStatus status = statusChecker.check(login);
        if (!status.ok()) {
            throw new TrainException("Could not reach IRCTC to verify account", HttpStatus.BAD_GATEWAY);
        }
        if (!status.valid()) {
            throw new TrainException(
                    "IRCTC account not found or not active. Ensure the account is registered and verified on IRCTC.");
        }
    }

    private static String requireLogin(String login) {
        if (login == null || login.isBlank()) {
            throw new TrainException("irctcUserLogin is required");
        }
        return login.trim();
    }

    private static void requireOtpType(String otpType) {
        if (otpType == null || !IrctcAccountConstants.OTP_TYPES.contains(otpType)) {
            throw new TrainException("otpType must be B (both), E (email), or M (mobile)");
        }
    }

    private static void requireReachable(IrctcResult result, String unreachableMessage) {
        if (result.isOk() && result.body() != null) {
            return;
        }
        HttpStatus status = switch (result.kind()) {
            case TIMEOUT -> HttpStatus.GATEWAY_TIMEOUT;
            case CIRCUIT_OPEN -> HttpStatus.SERVICE_UNAVAILABLE;
            default -> HttpStatus.BAD_GATEWAY;
        };
        throw new TrainException(unreachableMessage, status);
    }

    private ProxyOutput passthrough(IrctcResult result) {
        requireReachable(result, "IRCTC service unavailable");
        JsonNode data = result.body();
        String message = firstNonBlank(textOrNull(data, "status"), textOrNull(data, "error"),
                IrctcAccountConstants.DEFAULT_IRCTC_ERROR);
        if (data.hasNonNull("error")) {
            throw new TrainException(message);
        }
        return new ProxyOutput(message, mergeWithStatus(data));
    }

    private Map<String, Object> mergeWithStatus(JsonNode data) {
        Map<String, Object> merged = new LinkedHashMap<>();
        if (data != null && data.isObject()) {
            merged.putAll(objectMapper.convertValue(data, new TypeReference<LinkedHashMap<String, Object>>() { }));
        } else if (data != null) {
            merged.put("data", toPlain(data));
        }
        merged.put("status", 1);
        return merged;
    }

    private Object toPlain(JsonNode node) {
        return node == null ? null : objectMapper.convertValue(node, Object.class);
    }

    private static boolean flagTrue(JsonNode data, String field) {
        if (data == null || !data.hasNonNull(field)) {
            return false;
        }
        JsonNode v = data.get(field);
        return v.isBoolean() ? v.asBoolean() : "true".equalsIgnoreCase(v.asText());
    }

    private static Map<String, String> queryParams(String name, String value) {
        Map<String, String> params = new LinkedHashMap<>();
        putIfPresent(params, name, value);
        return params;
    }

    private static void putIfPresent(Map<String, String> params, String name, String value) {
        if (value != null && !value.isBlank()) {
            params.put(name, value);
        }
    }

    private static String encode(String value) {
        return UriUtils.encodePathSegment(value, StandardCharsets.UTF_8);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String textOrNull(JsonNode node, String field) {
        return node != null && node.hasNonNull(field) ? node.get(field).asText() : null;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private static IrctcAccountItem toItem(IrctcAccount a) {
        return new IrctcAccountItem(a.getId(), a.getIrctcUserLogin(), Boolean.TRUE.equals(a.getIsPrimary()),
                a.getStatus(), a.getCreatedAt() == null ? null : a.getCreatedAt().toString());
    }
}

package com.railcab.uam.auth;

import org.springframework.http.HttpHeaders;
import com.railcab.uam.common.UamCommonConstants;
import com.railcab.uam.audit.AuditLog;
import com.railcab.uam.audit.AuditLogServiceUseCase;
import com.railcab.uam.audit.authevent.AuthAuditService;
import com.railcab.uam.common.UamException;
import com.railcab.uam.refreshToken.RefreshTokenFailures;
import com.railcab.uam.users.UamUser;
import com.railcab.uam.dto.LoginRequest;
import com.railcab.uam.dto.LoginResponse;
import com.railcab.uam.dto.MfaChallengeRequiredResponse;
import com.railcab.uam.enums.UamEnums;
import com.railcab.uam.lockout.LoginAttemptServiceUseCase;
import com.railcab.uam.lockout.UserLoginSecurityServiceUseCase;
import com.railcab.uam.metrics.Outcome;
import com.railcab.uam.metrics.UamMetrics;
import com.railcab.uam.mfa.UserMfa;
import com.railcab.uam.mfa.UserMfaServiceUseCase;
import com.railcab.uam.users.repository.UamUserRepository;
import com.railcab.uam.usercredentials.UserCredentialServiceUseCase;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Optional;

/**
 * Decides WHETHER a caller may log in or refresh a session: credentials, account lockout, MFA
 * gating, account status, and the audit trail of that decision. Once a login/refresh is
 * authorized, {@link LoginSessionService} takes over -- device fingerprinting, session creation,
 * refresh-token issuance/rotation, and JWT minting live there, not here.
 */
@Service
public class AuthService implements AuthServiceUseCase {
    private final UamUserRepository userRepository;
    private final UserCredentialServiceUseCase userCredentialService;
    private final LoginAttemptServiceUseCase loginAttemptService;
    private final AuthAuditService authAuditService;
    private final UserMfaServiceUseCase userMfaService;
    private final UserLoginSecurityServiceUseCase userLoginSecurityService;
    private final AuditLogServiceUseCase auditLogService;
    private final LoginSessionService loginSessionService;
    private final HttpServletRequest httpRequest;
    private final UamMetrics metrics;

    public AuthService(UamUserRepository userRepository,
                       UserCredentialServiceUseCase userCredentialService,
                       LoginAttemptServiceUseCase loginAttemptService,
                       AuthAuditService authAuditService,
                       UserMfaServiceUseCase userMfaService,
                       UserLoginSecurityServiceUseCase userLoginSecurityService,
                       AuditLogServiceUseCase auditLogService,
                       LoginSessionService loginSessionService,
                       HttpServletRequest httpRequest,
                       UamMetrics metrics) {
        this.metrics = metrics;
        this.userRepository = userRepository;
        this.userCredentialService = userCredentialService;
        this.loginAttemptService = loginAttemptService;
        this.authAuditService = authAuditService;
        this.userMfaService = userMfaService;
        this.userLoginSecurityService = userLoginSecurityService;
        this.auditLogService = auditLogService;
        this.loginSessionService = loginSessionService;
        this.httpRequest = httpRequest;
    }

    public LoginOutput login(LoginInput input) {
        return metrics.recordLogin(() -> doLogin(input),
                out -> out.result() instanceof MfaChallengeRequiredResponse ? Outcome.MFA_REQUIRED : Outcome.SUCCESS);
    }

    private LoginOutput doLogin(LoginInput input) {
        LoginRequest request = input.request();
        if (loginAttemptService.isLocked(new LoginAttemptServiceUseCase.IsLockedInput(request.username())).locked()) {
            authAuditService.loginBlocked(request.username());
            throw new UamException(AuthConstants.LOGIN_LOCKED_MESSAGE);
        }
        UamUser user = resolveUser(request.username())
                .orElseThrow(() -> rejected(request.username(), AuthConstants.INVALID_CREDENTIALS_MESSAGE));
        if (user.getStatus() != UamEnums.UserStatus.ACTIVE) {
            throw rejected(user, UamCommonConstants.USER_NOT_ACTIVE_MESSAGE);
        }
        if (!userCredentialService.verifyPassword(
                new UserCredentialServiceUseCase.VerifyPasswordInput(user.getId(), request.password())).verified()) {
            throw rejected(user, AuthConstants.INVALID_CREDENTIALS_MESSAGE);
        }

        List<UserMfa> enabledMfa = userMfaService.listEnabledByUser(
                new UserMfaServiceUseCase.ListEnabledByUserInput(user.getId())).mfas();
        UserMfa mfa = MfaLoginGate.selectPrimary(enabledMfa);

        if (mfa != null) {
            if (!StringUtils.hasText(request.totpCode())) {
                loginAttemptService.recordSuccess(new LoginAttemptServiceUseCase.RecordSuccessInput(request.username()));
                return new LoginOutput(MfaChallengeRequiredResponse.required(mfa.getMfaType()));
            }
            if (!userMfaService.verifyCode(new UserMfaServiceUseCase.VerifyCodeInput(mfa, request.totpCode())).verified()) {
                throw rejected(user, AuthConstants.INVALID_AUTHENTICATOR_CODE_MESSAGE);
            }
        }

        loginAttemptService.recordSuccess(new LoginAttemptServiceUseCase.RecordSuccessInput(request.username()));
        return new LoginOutput(finishLogin(user, mfa != null));
    }

    public LoginViaExternalProviderOutput loginViaExternalProvider(LoginViaExternalProviderInput input) {
        return new LoginViaExternalProviderOutput(finishLogin(input.user(), true));
    }

    private LoginResponse finishLogin(UamUser user, boolean mfaVerified) {
        String ip = clientIp();
        String userAgent = userAgentHeader();
        LoginResponse response = loginSessionService.issue(user, ip, userAgent, mfaVerified);

        userLoginSecurityService.recordSuccess(new UserLoginSecurityServiceUseCase.RecordSuccessInput(user.getId(), ip));
        authAuditService.loginSucceeded(user);
        recordAuditLog(user, UamEnums.AuditAction.LOGIN, UamEnums.AuditStatus.SUCCESS, "Login succeeded", ip, userAgent);

        return response;
    }

    public RefreshOutput refresh(RefreshInput input) {
        return metrics.recordRefresh(() -> doRefresh(input));
    }

    private RefreshOutput doRefresh(RefreshInput input) {
        String rawRefreshToken = input.rawRefreshToken();
        if (!StringUtils.hasText(rawRefreshToken)) {
            throw new UamException("Refresh token is required");
        }
        LoginSessionService.ResolvedRefresh resolved = loginSessionService.resolveForRefresh(rawRefreshToken)
                .orElseThrow(RefreshTokenFailures::invalid);
        if (resolved.user().getStatus() != UamEnums.UserStatus.ACTIVE) {
            throw new UamException(UamCommonConstants.USER_NOT_ACTIVE_MESSAGE);
        }
        return new RefreshOutput(loginSessionService.rotate(resolved));
    }

    private void recordAuditLog(UamUser user, UamEnums.AuditAction action, UamEnums.AuditStatus status,
                                String remarks, String ip, String userAgent) {
        try {
            auditLogService.record(new AuditLogServiceUseCase.RecordInput(AuditLog.builder()
                    .tenantId(user.getTenantId())
                    .userId(user.getId())
                    .username(user.getUserName())
                    .entityType(AuthConstants.AUTH_SESSION_ENTITY)
                    .entityId(user.getId())
                    .action(action)
                    .status(status)
                    .remarks(remarks)
                    .ipAddress(ip)
                    .userAgent(userAgent)
                    .correlationId(MDC.get(UamCommonConstants.CORRELATION_ID_MDC_KEY))
                    .build()));
        } catch (RuntimeException ex) {
            // Best-effort: a broken audit write must never fail a login.
        }
    }

    // Login identifier can be a username, email, or mobile number — try each in turn.
    private Optional<UamUser> resolveUser(String identifier) {
        return userRepository.findByUserNameIgnoreCase(identifier)
                .or(() -> userRepository.findByEmailIgnoreCase(identifier))
                .or(() -> userRepository.findByPhone(identifier));
    }

    private String clientIp() {
        return ClientIpResolver.resolve(httpRequest);
    }

    private String userAgentHeader() {
        return httpRequest.getHeader(HttpHeaders.USER_AGENT);
    }

    // User couldn't even be resolved from the identifier -- nothing to attribute the failure to.
    private UamException rejected(String username, String message) {
        loginAttemptService.recordFailure(new LoginAttemptServiceUseCase.RecordFailureInput(username));
        authAuditService.loginFailed(username, message);
        return new UamException(message);
    }

    // Failure on a resolved account (bad password / inactive / bad TOTP code) -- also update the
    // real UserLoginSecurity record and audit trail so the self-service screens reflect it.
    private UamException rejected(UamUser user, String message) {
        loginAttemptService.recordFailure(new LoginAttemptServiceUseCase.RecordFailureInput(user.getUserName()));
        authAuditService.loginFailed(user.getUserName(), message);
        boolean locked = loginAttemptService.isLocked(new LoginAttemptServiceUseCase.IsLockedInput(user.getUserName())).locked();
        String ip = clientIp();
        userLoginSecurityService.recordFailure(new UserLoginSecurityServiceUseCase.RecordFailureInput(user.getId(), ip, locked));
        recordAuditLog(user, UamEnums.AuditAction.LOGIN, UamEnums.AuditStatus.FAILURE, message, ip, userAgentHeader());
        return new UamException(message);
    }
}

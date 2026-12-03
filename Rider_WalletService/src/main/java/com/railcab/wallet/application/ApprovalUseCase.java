package com.railcab.wallet.application;

import java.math.BigDecimal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.wallet.application.view.ApprovalSubmitted;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.ApprovalWorkflow;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.railcab.wallet.application.ApprovalConstants.*;

/**
 * Maker-checker for large manual money movements, through the platform's approval process (Workflow change requests). A
 * grant, float top-up or adjustment at or above the threshold is sent for approval; a different administrator reviews it under
 * Change Requests; when approved the approval process calls back and the wallet posts exactly what was asked, once.
 */
@Service
public class ApprovalUseCase {

    private final ApprovalWorkflow workflow;
    private final AdminLedgerUseCase ledger;
    private final ApprovalPolicy policy;
    private final ApprovalSigner signer;
    private final ObjectMapper json;
    private final String callbackBaseUrl;
    private final String flowKey;

    public ApprovalUseCase(ApprovalWorkflow workflow, AdminLedgerUseCase ledger, ApprovalPolicy policy, ApprovalSigner signer,
                           ObjectMapper json,
                           @Value("${railcab.wallet.approval.callback-base-url:}") String callbackBaseUrl,
                           @Value("${railcab.wallet.approval.flow-key:wallet-approval}") String flowKey) {
        this.workflow = workflow;
        this.ledger = ledger;
        this.policy = policy;
        this.signer = signer;
        this.json = json;
        this.callbackBaseUrl = callbackBaseUrl == null ? "" : callbackBaseUrl.trim().replaceAll(TRAILING_SLASHES, "");
        this.flowKey = flowKey;
    }

    /** Sends a grant for approval. */
    public ApprovalSubmitted requestGrant(CallerIdentity admin, String bearer, WalletCommands.Grant c) {
        Money amount = Inputs.positiveAmount(c.amount());
        String user = Inputs.required(c.userId(), "userId");
        return submit(admin, bearer, ACTION_GRANT, user, amount, Inputs.required(c.appCode(), "appCode"), Inputs.required(c.reason(), "reason"),
                Map.of(FIELD_USER_ID, user));
    }

    /** Sends a float top-up for approval. */
    public ApprovalSubmitted requestFloatTopUp(CallerIdentity admin, String bearer, WalletCommands.FloatTopUp c) {
        Money amount = Inputs.positiveAmount(c.amount());
        String agent = Inputs.required(c.agentUserId(), "agentUserId");
        return submit(admin, bearer, ACTION_FLOAT_TOPUP, agent, amount, Inputs.required(c.appCode(), "appCode"), Inputs.required(c.reason(), "reason"),
                Map.of(FIELD_AGENT_USER_ID, agent));
    }

    /** Sends an adjustment for approval. */
    public ApprovalSubmitted requestAdjustment(CallerIdentity admin, String bearer, WalletCommands.Adjustment c) {
        Money amount = Inputs.positiveAmount(c.amount());
        String account = Inputs.required(c.accountId(), "accountId");
        return submit(admin, bearer, ACTION_ADJUSTMENT, account, amount, Inputs.required(c.appCode(), "appCode"), Inputs.required(c.reason(), "reason"),
                Map.of(FIELD_ACCOUNT_ID, account, FIELD_DIRECTION, Inputs.required(c.direction(), "direction")));
    }

    private ApprovalSubmitted submit(CallerIdentity admin, String bearer, String action, String subject, Money amount, String app,
                                     String reason, Map<String, String> extra) {
        if (!policy.requiresApproval(amount)) {
            throw Inputs.invalid("This amount does not need approval; do it directly");
        }
        if (callbackBaseUrl.isBlank()) {
            throw new WalletDomainException(WalletErrorCode.DOWNSTREAM_UNAVAILABLE,
                    "Approval is not configured (railcab.wallet.approval.callback-base-url). Nothing was sent.");
        }
        if (bearer == null || bearer.isBlank()) {
            throw new WalletDomainException(WalletErrorCode.FORBIDDEN, "A user token is required");
        }
        String requestKey = UUID.randomUUID().toString();
        String amountText = amount.value().toPlainString();
        String direction = extra.getOrDefault(FIELD_DIRECTION, "");
        Map<String, Object> after = new LinkedHashMap<>();
        after.put(FIELD_ACTION, action);
        after.put(FIELD_TENANT_ID, admin.tenantId());
        after.put(FIELD_SUBJECT, subject);
        after.putAll(extra);
        after.put(FIELD_AMOUNT, amountText);
        after.put(FIELD_APP_CODE, app);
        after.put(FIELD_REASON, reason);
        after.put(FIELD_REQUESTED_BY, admin.userId());
        after.put(FIELD_REQUEST_KEY, requestKey);
        after.put(FIELD_SIGNATURE, signer.sign(action, admin.tenantId(), subject, direction, amountText, app, reason, admin.userId(), requestKey));
        Map<String, Object> before = Map.of(FIELD_POSTED, false, FIELD_REQUEST_KEY, requestKey);
        var submitted = workflow.submit(new ApprovalWorkflow.Submission(SUBJECT_TYPE, subject,
                title(action, amountText, app, subject), reason, before, after, callbackBaseUrl + APPLY_PATH, flowKey), bearer);
        return new ApprovalSubmitted(submitted.changeRequestId(), submitted.status());
    }

    private static String title(String action, String amount, String app, String subject) {
        String what = switch (action) {
            case ACTION_GRANT -> "Grant";
            case ACTION_FLOAT_TOPUP -> "Float top-up";
            default -> "Adjustment";
        };
        return what + " " + amount + " " + app + " to " + subject;
    }

    /**
     * Called by the approval process after approval with the stored request. Verifies it is genuine, then posts it keyed by the
     * change request so a retry posts once. A refused request throws {@link WalletDomainException} (a permanent failure: it is
     * answered 409 and not retried); an infrastructure failure propagates (and is retried).
     */
    public void apply(String body) {
        JsonNode root;
        try {
            root = json.readTree(body);
        } catch (JsonProcessingException e) {
            throw Inputs.invalid("The approved request could not be read");
        }
        String changeRequestId = text(root, FIELD_CHANGE_REQUEST_ID);
        JsonNode after = root.path(FIELD_AFTER);
        String action = text(after, FIELD_ACTION);
        String tenant = text(after, FIELD_TENANT_ID);
        String subject = text(after, FIELD_SUBJECT);
        String direction = after.hasNonNull(FIELD_DIRECTION) ? text(after, FIELD_DIRECTION) : "";
        String amount = text(after, FIELD_AMOUNT);
        String app = text(after, FIELD_APP_CODE);
        String reason = text(after, FIELD_REASON);
        String maker = text(after, FIELD_REQUESTED_BY);
        String requestKey = text(after, FIELD_REQUEST_KEY);
        if (!signer.verify(text(after, FIELD_SIGNATURE), action, tenant, subject, direction, amount, app, reason, maker, requestKey)) {
            throw new WalletDomainException(WalletErrorCode.FORBIDDEN, "The approved request is not one this wallet created");
        }
        String approvedBy = root.hasNonNull(FIELD_APPROVED_BY) ? root.get(FIELD_APPROVED_BY).asText() : UNKNOWN_APPROVER;
        String stamped = reason + " [approved by " + approvedBy + ", asked by " + maker + ", change request " + changeRequestId + "]";
        CallerIdentity actor = new CallerIdentity(SERVICE_USER, WalletApplicationConstants.SERVICE_ROLE, List.of(WalletApplicationConstants.SERVICE_ROLE), null, tenant, true);
        // The posting key is the SIGNED request key, so the same signed request posts once however many change requests carry it.
        String key = KEY_PREFIX + requestKey;
        // the signed text is what was approved; it was written from Money, so it reads back exactly
        BigDecimal approvedAmount = Money.of(amount).value();
        switch (action) {
            case ACTION_GRANT -> ledger.grant(actor, key, changeRequestId, new WalletCommands.Grant(target(after, FIELD_USER_ID, subject), approvedAmount, app, stamped), true);
            case ACTION_FLOAT_TOPUP -> ledger.floatTopUp(actor, key, changeRequestId, new WalletCommands.FloatTopUp(target(after, FIELD_AGENT_USER_ID, subject), approvedAmount, app, stamped), true);
            case ACTION_ADJUSTMENT -> ledger.adjust(actor, key, changeRequestId, new WalletCommands.Adjustment(target(after, FIELD_ACCOUNT_ID, subject), direction, approvedAmount, app, stamped), true);
            default -> throw Inputs.invalid("Unknown action " + action);
        }
    }

    /** Who or what is paid: it must be exactly the signed subject, never a value that was not signed. */
    private static String target(JsonNode after, String field, String signedSubject) {
        String value = text(after, field);
        if (!value.equals(signedSubject)) {
            throw new WalletDomainException(WalletErrorCode.FORBIDDEN, "The approved request is not one this wallet created");
        }
        return value;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull() || value.asText().isBlank()) {
            throw Inputs.invalid("The approved request is missing " + field);
        }
        return value.asText();
    }
}

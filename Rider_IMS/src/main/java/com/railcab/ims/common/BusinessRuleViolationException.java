package com.railcab.ims.common;

import org.springframework.http.HttpStatus;

/**
 * §9.4 422 business-rule-violation — a named rule from §7 failed; the rule id is included in the
 * response so a caller (or QA's traceability matrix, §13) can look up exactly which invariant fired.
 */
public class BusinessRuleViolationException extends ImsException {
    private final String ruleId;

    public BusinessRuleViolationException(String ruleId, String message) {
        super(message);
        this.ruleId = ruleId;
    }

    public String ruleId() {
        return ruleId;
    }

    @Override
    public HttpStatus status() {
        return HttpStatus.UNPROCESSABLE_ENTITY;
    }

    @Override
    public String type() {
        return "business-rule-violation";
    }
}

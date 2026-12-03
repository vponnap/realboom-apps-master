package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** The customer's agent verified their personal details; the customer cannot change them, the agent can. */
public class PersonalDetailsLockedException extends ApiException {
    public PersonalDetailsLockedException() {
        super(HttpStatus.FORBIDDEN, "PERSONAL_DETAILS_LOCKED",
                "Your personal details were verified by your agent and cannot be changed here. Please contact your agent");
    }
}

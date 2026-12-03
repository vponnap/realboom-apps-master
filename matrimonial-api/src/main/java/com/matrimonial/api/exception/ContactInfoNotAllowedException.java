package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/**
 * The text carries a phone number, e-mail address, link or handle. Contact details are not shared between customers; introductions
 * go through the managing agent. The code lets the apps show a translated message.
 */
public class ContactInfoNotAllowedException extends ApiException {
    public ContactInfoNotAllowedException() {
        super(HttpStatus.BAD_REQUEST, "CONTACT_INFO_NOT_ALLOWED",
                "Phone numbers, e-mail addresses and links cannot be shared here. Your agent arranges introductions");
    }
}

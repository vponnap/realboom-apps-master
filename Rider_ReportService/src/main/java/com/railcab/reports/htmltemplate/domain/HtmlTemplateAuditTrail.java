package com.railcab.reports.htmltemplate.domain;

import java.time.Instant;

/**
 * Port: records HTML-template changes in the domain audit trail. Only a content hash and size are recorded, never the
 * template body (it may embed personal data such as a signature image).
 */
public interface HtmlTemplateAuditTrail {

    /** What happened to the template. */
    enum Action {
        CREATE, UPDATE, DELETE
    }

    /** Hash and size of a template body at one point in time. */
    record BodyFingerprint(String sha256, Integer bytes) {
    }

    /**
     * One change.
     *
     * @param action       create, update or delete
     * @param templateId   template id
     * @param templateCode template code
     * @param templateName template name
     * @param productName  application
     * @param version      template version after the change
     * @param actor        user who made the change
     * @param at           when
     * @param before       body before the change ({@code null} on create)
     * @param after        body after the change ({@code null} on delete)
     */
    record Change(Action action, String templateId, String templateCode, String templateName, String productName,
            Integer version, String actor, Instant at, BodyFingerprint before, BodyFingerprint after) {
    }

    /** Records one change; must not throw (a failure is logged). */
    void record(Change change);
}

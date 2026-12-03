package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings of customers' complaints about their agents: how long the franchise has before HQ takes over, and the background escalation. */
@Data
@ConfigurationProperties(prefix = "app.complaints")
public class ComplaintProperties {

    /** Hours the customer's franchise has to resolve or escalate a complaint before it goes to HQ by itself. */
    private int franchiseResponseHours = 72;

    /** Whether overdue complaints are escalated in the background. */
    private boolean escalationEnabled = true;

    /** Pause between escalation rounds, in milliseconds. */
    private long escalationDelayMs = 3_600_000;

    /** Most complaints handled in one round. */
    private int escalationBatchSize = 50;

    /** Most complaints one list call returns. */
    private int listLimit = 200;
}

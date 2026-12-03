package com.railcab.config.qa.domain;

import java.util.Optional;

/** Port to Jenkins: starts a QA build. Implemented by an HTTP adapter; the call is never retried. */
public interface QaJenkinsGateway {

    /** Whether starting builds is switched on and configured. */
    boolean enabled();

    /**
     * Starts a build.
     *
     * @param request what to run
     * @return the queue address Jenkins gave, if it gave one
     * @throws QaTriggerUnavailableException when Jenkins is down or refuses
     */
    Optional<String> start(QaBuildRequest request);
}

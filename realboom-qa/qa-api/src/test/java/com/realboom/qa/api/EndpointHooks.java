package com.realboom.qa.api;

import com.realboom.qa.core.EndpointLog;
import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.Scenario;

import java.nio.charset.StandardCharsets;

/**
 * Attaches the list of API endpoints a scenario called to its result, so the QA portal's API endpoint inventory can show which
 * documented endpoints the tests reach (see {@link EndpointLog} for what is kept).
 */
public class EndpointHooks {

    @Before(order = 0)
    public void start() {
        EndpointLog.clear();
    }

    @After(order = 1000)
    public void attach(Scenario scenario) {
        String json = EndpointLog.toJson();
        if (json != null) {
            scenario.attach(json.getBytes(StandardCharsets.UTF_8), EndpointLog.MIME_TYPE, "endpoints");
        }
        EndpointLog.clear();
    }
}

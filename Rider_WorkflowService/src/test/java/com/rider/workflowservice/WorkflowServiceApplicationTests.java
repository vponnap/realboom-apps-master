package com.rider.workflowservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class WorkflowServiceApplicationTests {

    @Test
    void contextLoads() {
        // Verifies the full application context (Flowable engine + H2, generic-review.bpmn20.xml
        // deployment, JWT filter, controllers, services) wires up correctly.
    }
}

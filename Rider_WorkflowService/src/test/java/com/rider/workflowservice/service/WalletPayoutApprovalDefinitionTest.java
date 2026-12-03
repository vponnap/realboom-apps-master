package com.rider.workflowservice.service;

import org.flowable.bpmn.converter.BpmnXMLConverter;
import org.flowable.common.engine.impl.util.io.InputStreamSource;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The bundled wallet-payout-approval flow passes the rules every admin-deployed flow must. */
class WalletPayoutApprovalDefinitionTest {

    @Test
    void theBundledPayoutFlowPassesTheServicesOwnDefinitionRules() throws Exception {
        try (InputStream in = new ClassPathResource("processes/wallet-payout-approval.bpmn20.xml").getInputStream()) {
            var model = new BpmnXMLConverter().convertToBpmnModel(
                    new InputStreamSource(new ByteArrayInputStream(in.readAllBytes())), true, true);
            assertEquals(List.of(), ProcessDefinitionRules.violations(model));
        }
    }
}

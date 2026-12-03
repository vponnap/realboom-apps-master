package com.rider.workflowservice.controller;

import com.rider.workflowservice.dto.DefinitionXmlRequest;
import com.rider.workflowservice.dto.ResponseObject;
import com.rider.workflowservice.exception.WorkflowException;
import com.rider.workflowservice.security.AuthPrincipal;
import com.rider.workflowservice.service.DefinitionProposalService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class DefinitionProposalControllerTest {

    private DefinitionProposalService proposals;
    private DefinitionProposalController controller;
    private final AuthPrincipal admin = new AuthPrincipal("u1", "SUPER_ADMIN", List.of("SUPER_ADMIN"));
    private final AuthPrincipal staff = new AuthPrincipal("u2", "REVIEWER", List.of("REVIEWER"));

    @BeforeEach
    void setUp() {
        proposals = Mockito.mock(DefinitionProposalService.class);
        controller = new DefinitionProposalController(proposals);
        ReflectionTestUtils.setField(controller, "deployRoles", List.of("SUPER_ADMIN"));
        ReflectionTestUtils.setField(controller, "requireNote", true);
    }

    private static void assertForbidden(ResponseEntity<ResponseObject> r) {
        assertEquals(HttpStatus.FORBIDDEN, r.getStatusCode());
        assertFalse(r.getBody().isStatus());
        assertTrue(r.getBody().getErrorMsg().contains("SUPER_ADMIN"));
    }

    @Test
    void nobodyWithoutADeployRoleMayDoAnything() {
        DefinitionXmlRequest xml = new DefinitionXmlRequest("<x/>", "n");

        assertForbidden(controller.propose(staff, xml));
        assertForbidden(controller.list(staff, null, null));
        assertForbidden(controller.get(null, "p1"));
        assertForbidden(controller.approve(new AuthPrincipal("u", null, List.of()), "p1"));
        assertForbidden(controller.reject(staff, "p1", Map.of()));
        assertForbidden(controller.withdraw(staff, "p1"));
        verifyNoInteractions(proposals);
    }

    @Test
    void proposeCreatesAndAttributesToTheCaller() {
        ResponseEntity<ResponseObject> r = controller.propose(admin, new DefinitionXmlRequest("<x/>", "why"));

        assertEquals(HttpStatus.CREATED, r.getStatusCode());
        verify(proposals).propose("<x/>", "why", "u1");
    }

    @Test
    void proposeNeedsANoteWhenConfigured() {
        assertThrows(WorkflowException.class, () -> controller.propose(admin, new DefinitionXmlRequest("<x/>", " ")));
        assertThrows(WorkflowException.class, () -> controller.propose(admin, new DefinitionXmlRequest("<x/>", null)));
        verifyNoInteractions(proposals);
    }

    @Test
    void proposeWithoutNoteIsAllowedWhenNotRequired() {
        ReflectionTestUtils.setField(controller, "requireNote", false);

        assertEquals(HttpStatus.CREATED, controller.propose(admin, new DefinitionXmlRequest("<x/>")).getStatusCode());
        verify(proposals).propose("<x/>", null, "u1");
    }

    @Test
    void readAndDecideDelegateToTheService() {
        assertEquals(HttpStatus.OK, controller.list(admin, "k", "PENDING").getStatusCode());
        assertEquals(HttpStatus.OK, controller.get(admin, "p1").getStatusCode());
        assertEquals(HttpStatus.OK, controller.approve(admin, "p1").getStatusCode());
        assertEquals(HttpStatus.OK, controller.reject(admin, "p1", Map.of("reason", "no")).getStatusCode());
        assertEquals(HttpStatus.OK, controller.reject(admin, "p2", null).getStatusCode());
        assertEquals(HttpStatus.OK, controller.withdraw(admin, "p3").getStatusCode());

        verify(proposals).list("k", "PENDING");
        verify(proposals).get("p1");
        verify(proposals).approve("p1", "u1");
        verify(proposals).reject("p1", "u1", "no");
        verify(proposals).reject("p2", "u1", null);
        verify(proposals).withdraw("p3", "u1");
    }
}

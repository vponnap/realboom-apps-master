package com.rider.workflowservice.controller;

import com.rider.workflowservice.dto.DefinitionXmlRequest;
import com.rider.workflowservice.dto.ResponseObject;
import com.rider.workflowservice.exception.WorkflowException;
import com.rider.workflowservice.security.AuthPrincipal;
import com.rider.workflowservice.service.ProcessDefinitionService;
import com.rider.workflowservice.service.ProcessMigrationService;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class DefinitionControllerTest {

    private ProcessDefinitionService definitions;
    private ProcessMigrationService migration;
    private DefinitionController controller;

    private final AuthPrincipal admin = new AuthPrincipal("u1", "SUPER_ADMIN", List.of("SUPER_ADMIN"), "admin", false, "org-a");
    private final AuthPrincipal staff = new AuthPrincipal("u2", "REVIEWER", List.of("REVIEWER"));
    private final AuthPrincipal customer = new AuthPrincipal("u3", "CUSTOMER", List.of("CUSTOMER"));

    @BeforeEach
    void setUp() {
        definitions = Mockito.mock(ProcessDefinitionService.class);
        migration = Mockito.mock(ProcessMigrationService.class);
        controller = new DefinitionController(definitions, migration);
        ReflectionTestUtils.setField(controller, "requireNote", true);
        ReflectionTestUtils.setField(controller, "requireApproval", false);
        ReflectionTestUtils.setField(controller, "deployRoles", List.of("SUPER_ADMIN"));
    }

    private static void assertForbidden(ResponseEntity<ResponseObject> response) {
        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertFalse(response.getBody().isStatus());
        assertFalse(response.getBody().getErrorMsg().isBlank());
    }

    @Test
    void staffMayReadButEndUsersAndAnonymousMayNot() {
        assertEquals(HttpStatus.OK, controller.list(staff).getStatusCode());
        assertEquals(HttpStatus.OK, controller.get(staff, "k", 2).getStatusCode());
        assertEquals(HttpStatus.OK, controller.graph(staff, "k", null).getStatusCode());
        verify(definitions).get("k", 2);
        verify(definitions).graph("k", null);

        assertForbidden(controller.list(customer));
        assertForbidden(controller.list(null));
        assertForbidden(controller.get(new AuthPrincipal("d", "DRIVER", List.of()), "k", null));
        assertForbidden(controller.graph(customer, "k", null));
    }

    @Test
    @SuppressWarnings("unchecked")
    void settingsReportApprovalAndNoteRequirements() {
        ReflectionTestUtils.setField(controller, "requireApproval", true);

        Map<String, Object> body = (Map<String, Object>) controller.settings(staff).getBody().getObject();

        assertEquals(true, body.get("requireApproval"));
        assertEquals(true, body.get("requireNote"));
        assertForbidden(controller.settings(customer));
    }

    @Test
    void onlyDeployersMayValidatePreviewDeployAndMigrate() {
        DefinitionXmlRequest xml = new DefinitionXmlRequest("<x/>", "note");

        assertForbidden(controller.validate(staff, xml));
        assertForbidden(controller.previewGraph(null, xml));
        assertForbidden(controller.deploy(new AuthPrincipal("u", null, List.of()), xml));
        assertForbidden(controller.migrate(staff, "k", true));
        Mockito.verifyNoInteractions(migration);
        verify(definitions, never()).deploy(any(), any(), any(), any(), any());
    }

    @Test
    void validateAndPreviewDelegateWithTheCallersOrganization() {
        DefinitionXmlRequest xml = new DefinitionXmlRequest("<x/>");

        assertEquals(HttpStatus.OK, controller.validate(admin, xml).getStatusCode());
        assertEquals(HttpStatus.OK, controller.previewGraph(admin, xml).getStatusCode());

        verify(definitions).validate("<x/>", "org-a");
        verify(definitions).graphOf("<x/>");
    }

    @Test
    void deployNeedsANoteWhenConfigured() {
        assertThrows(WorkflowException.class, () -> controller.deploy(admin, new DefinitionXmlRequest("<x/>", "  ")));
        assertThrows(WorkflowException.class, () -> controller.deploy(admin, new DefinitionXmlRequest("<x/>", null)));
        verify(definitions, never()).deploy(any(), any(), any(), any(), any());
    }

    @Test
    void deployWithANoteIsAttributedToTheCallerAndTheirOrganization() {
        ResponseEntity<ResponseObject> response = controller.deploy(admin, new DefinitionXmlRequest("<x/>", "why"));

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertTrue(response.getBody().isStatus());
        verify(definitions).deploy("<x/>", "u1", "why", null, "org-a");
    }

    @Test
    void deployWithoutNoteIsAllowedWhenNotRequired() {
        ReflectionTestUtils.setField(controller, "requireNote", false);

        controller.deploy(admin, new DefinitionXmlRequest("<x/>"));

        verify(definitions).deploy("<x/>", "u1", null, null, "org-a");
    }

    @Test
    void directDeployIsRefusedWhenApprovalIsRequired() {
        ReflectionTestUtils.setField(controller, "requireApproval", true);

        assertThrows(WorkflowException.class, () -> controller.deploy(admin, new DefinitionXmlRequest("<x/>", "why")));
        verify(definitions, never()).deploy(any(), any(), any(), any(), any());
    }

    @Test
    void migrateDelegatesWithTheDryRunFlag() {
        assertEquals(HttpStatus.OK, controller.migrate(admin, "k", false).getStatusCode());

        verify(migration).migrate("k", false, "u1");
    }
}

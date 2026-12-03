package com.rider.workflowservice.service;

import com.rider.workflowservice.exception.WorkflowException;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.repository.ProcessDefinitionQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Process lookup: exists, missing, suspended, and never another organization's definition. */
class ProcessAvailabilityServiceTest {

    private final List<ProcessDefinition> deployed = new ArrayList<>();
    private ProcessDefinitionQuery query;
    private ProcessAvailabilityService service;

    @BeforeEach
    void setUp() {
        RepositoryService repository = Mockito.mock(RepositoryService.class);
        query = Mockito.mock(ProcessDefinitionQuery.class, Mockito.RETURNS_SELF);
        when(repository.createProcessDefinitionQuery()).thenReturn(query);
        when(query.list()).thenAnswer(i -> new ArrayList<>(deployed));
        service = new ProcessAvailabilityService(repository);
    }

    private static ProcessDefinition definition(int version, String tenantId, boolean suspended) {
        ProcessDefinition d = Mockito.mock(ProcessDefinition.class);
        when(d.getVersion()).thenReturn(version);
        when(d.getTenantId()).thenReturn(tenantId);
        when(d.isSuspended()).thenReturn(suspended);
        return d;
    }

    @Test
    void aSharedDefinitionExistsForEveryOrganization() {
        deployed.add(definition(1, "", false));

        assertTrue(service.isAvailable(" generic-review ", "org-a"));
        assertTrue(service.isAvailable("generic-review", "org-b"));
        verify(query, Mockito.atLeastOnce()).processDefinitionKey("generic-review");
    }

    @Test
    void aDefinitionWithNullTenantIsShared() {
        deployed.add(definition(1, null, false));

        assertTrue(service.isAvailable("generic-review", "org-a"));
    }

    @Test
    void anUnknownKeyDoesNotExist() {
        assertFalse(service.isAvailable("nope", "org-a"));
    }

    @Test
    void anOrganizationsOwnDefinitionExistsOnlyForThatOrganization() {
        deployed.add(definition(1, "org-a", false));

        assertTrue(service.isAvailable("custom", "org-a"));
        assertFalse(service.isAvailable("custom", "org-b"));
    }

    @Test
    void aSuspendedLatestVersionDoesNotCount() {
        deployed.add(definition(1, "", false));
        deployed.add(definition(2, "", true));

        assertFalse(service.isAvailable("generic-review", "org-a"));
    }

    @Test
    void anotherOrganizationsNewerVersionDoesNotHideTheSharedOne() {
        deployed.add(definition(1, "", false));
        deployed.add(definition(5, "org-b", true));

        assertTrue(service.isAvailable("generic-review", "org-a"));
    }

    @Test
    void blankParametersAreRejected() {
        for (String[] p : new String[][]{{null, "o"}, {" ", "o"}, {"k", null}, {"k", " "}}) {
            WorkflowException e = assertThrows(WorkflowException.class, () -> service.isAvailable(p[0], p[1]));
            assertTrue(e.getMessage().contains("required"));
        }
    }
}

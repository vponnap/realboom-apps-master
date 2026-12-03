package com.rider.workflowservice.allocation;

import com.rider.workflowservice.common.CommonConstants;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.workflowservice.callback.CallbackOutboxService;
import com.rider.workflowservice.config.CorrelationIdFilter;
import com.rider.workflowservice.dto.CallbackPayload;
import com.rider.workflowservice.notification.NotificationEvents;
import org.flowable.bpmn.model.FlowElement;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.task.api.Task;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Tells the owner of a request who one of its steps was allocated to, for steps marked {@code rider:reportAllocation="true"}
 * (for example the matrimony RM case, whose ticket holder is the relationship manager). It uses the same saved,
 * retried callback as the end-of-flow decision, with decision {@value #DECISION}; the owner needs no polling.
 */
@Component
public class AllocationReporter {

    /** The decision value of an allocation callback. */
    public static final String DECISION = "ALLOCATED";
    /** Variable carrying the user the step was allocated to. */
    public static final String VAR_ALLOCATED_TO = "allocatedTo";
    public static final String VAR_TASK_ID = "allocatedTaskId";

    private final RepositoryService repositoryService;
    private final RuntimeService runtimeService;
    private final CallbackOutboxService outbox;
    private final ObjectMapper objectMapper;

    public AllocationReporter(RepositoryService repositoryService, RuntimeService runtimeService,
                              CallbackOutboxService outbox, ObjectMapper objectMapper) {
        this.repositoryService = repositoryService;
        this.runtimeService = runtimeService;
        this.outbox = outbox;
        this.objectMapper = objectMapper;
    }

    /** Queues the allocation callback when the task's step asks for it and the instance has a callback address. */
    public void reportIfAsked(Task task, String userId) {
        FlowElement step = repositoryService.getBpmnModel(task.getProcessDefinitionId()).getFlowElement(task.getTaskDefinitionKey());
        if (step == null || !"true".equalsIgnoreCase(step.getAttributeValue(NotificationEvents.EXTENSION_NAMESPACE,
                NotificationEvents.ATTR_REPORT_ALLOCATION))) {
            return;
        }
        Map<String, Object> variables = new HashMap<>(runtimeService.getVariables(task.getProcessInstanceId()));
        Object callbackUrl = variables.get("callbackUrl");
        if (callbackUrl == null || callbackUrl.toString().isBlank()) {
            return;
        }
        variables.put(VAR_ALLOCATED_TO, userId);
        variables.put(VAR_TASK_ID, task.getId());
        CallbackPayload payload = new CallbackPayload(task.getProcessInstanceId(), variables.get(CommonConstants.VAR_SUBJECT_TYPE),
                variables.get(CommonConstants.VAR_SUBJECT_ID), DECISION, variables);
        try {
            outbox.enqueue(task.getProcessInstanceId(), DECISION + ":" + task.getId(), callbackUrl.toString(),
                    objectMapper.writeValueAsString(payload), MDC.get(CorrelationIdFilter.MDC_KEY));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialise the allocation callback for " + task.getProcessInstanceId(), e);
        }
    }
}

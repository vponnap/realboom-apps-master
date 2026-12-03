package com.rider.workflowservice.flowable;

import com.rider.workflowservice.common.CommonConstants;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.workflowservice.callback.CallbackOutboxService;
import com.rider.workflowservice.config.CorrelationIdFilter;
import com.rider.workflowservice.dto.CallbackPayload;
import com.rider.workflowservice.service.TaskCandidates;
import lombok.extern.slf4j.Slf4j;
import org.flowable.engine.delegate.DelegateExecution;
import org.flowable.engine.delegate.ExecutionListener;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Registered as a BPMN "end" executionListener (delegateExpression="${workflowCallbackListener}")
 * on generic-review.bpmn20.xml's end events — see that file. Fires once per process instance,
 * when the instance reaches an end event, i.e. on completion.
 *
 * Reads the instance's own process variables (callbackUrl, subjectType, subjectId, decision,
 * plus anything else the caller set) and SAVES them as a callback in {@code workflow_callbacks}, in the very
 * transaction that completes the instance. No HTTP call is made here: {@link CallbackOutboxService} delivers
 * after the commit, retries with backoff if the owner is down, and gives up visibly (FAILED) only after
 * {@code workflow.callbacks.max-attempts}. So the engine's own state transition is never held up or rolled back by a
 * slow or unreachable owner, and a decision is never lost to a failed call. A missing callbackUrl is logged and
 * skipped (nothing to deliver to); a failure to save propagates and rolls the completion back, since finishing a
 * review nobody will hear about is the worse outcome.
 */
@Component("workflowCallbackListener")
@Slf4j
public class WorkflowCallbackListener implements ExecutionListener {

    private static final long serialVersionUID = 1L;

    private final transient CallbackOutboxService outbox;
    private final transient ObjectMapper objectMapper;

    public WorkflowCallbackListener(CallbackOutboxService outbox, ObjectMapper objectMapper) {
        this.outbox = outbox;
        this.objectMapper = objectMapper;
    }

    @Override
    public void notify(DelegateExecution execution) {
        // An end event can say how the request ended (rider:outcome). It decides when several steps ran side by
        // side, where "decision" would only hold whichever step finished last.
        var element = execution.getCurrentFlowElement();
        String outcome = element == null ? null
                : element.getAttributeValue(com.rider.workflowservice.notification.NotificationEvents.EXTENSION_NAMESPACE,
                        com.rider.workflowservice.notification.NotificationEvents.ATTR_OUTCOME);
        if (outcome != null && !outcome.isBlank()) {
            execution.setVariable(CommonConstants.VAR_DECISION, outcome.trim().toUpperCase());
        }
        Map<String, Object> variables = new HashMap<>(execution.getVariables());
        Object callbackUrlObj = variables.get("callbackUrl");
        if (callbackUrlObj == null || callbackUrlObj.toString().isBlank()) {
            log.warn("Process instance {} completed with no callbackUrl variable set — skipping callback",
                    execution.getProcessInstanceId());
            return;
        }

        CallbackPayload payload = new CallbackPayload(
                execution.getProcessInstanceId(),
                variables.get(CommonConstants.VAR_SUBJECT_TYPE),
                variables.get(CommonConstants.VAR_SUBJECT_ID),
                variables.get(CommonConstants.VAR_DECISION),
                variables);
        outbox.enqueue(execution.getProcessInstanceId(), variables.get(CommonConstants.VAR_DECISION), callbackUrlObj.toString(),
                toJson(payload), MDC.get(CorrelationIdFilter.MDC_KEY),
                variables.get(TaskCandidates.ORGANIZATION_VARIABLE) == null ? null : variables.get(TaskCandidates.ORGANIZATION_VARIABLE).toString());
    }

    /** The payload as JSON; a variable Jackson cannot write is sent as its text rather than losing the whole callback. */
    private String toJson(CallbackPayload payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            Map<String, Object> safe = new HashMap<>();
            if (payload.variables() != null) {
                payload.variables().forEach((k, v) -> safe.put(k, v == null ? null : v.toString()));
            }
            try {
                return objectMapper.writeValueAsString(new CallbackPayload(payload.instanceId(),
                        payload.subjectType() == null ? null : payload.subjectType().toString(),
                        payload.subjectId() == null ? null : payload.subjectId().toString(),
                        payload.decision() == null ? null : payload.decision().toString(), safe));
            } catch (JsonProcessingException again) {
                throw new IllegalStateException("Cannot serialise the callback for instance " + payload.instanceId(), again);
            }
        }
    }
}

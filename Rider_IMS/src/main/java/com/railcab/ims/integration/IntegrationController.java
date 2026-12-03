package com.railcab.ims.integration;

import java.time.Instant;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.ims.common.PageResult;
import com.railcab.ims.enums.ImsEnums.IntegrationChannel;
import com.railcab.ims.security.ActorContext;

/** §5.13 Integrations (INT). */
@RestController
public class IntegrationController {

    private final IntegrationServiceUseCase service;
    private final ActorContext actorContext;

    public IntegrationController(IntegrationServiceUseCase service, ActorContext actorContext) {
        this.service = service;
        this.actorContext = actorContext;
    }

    public record SubmitMessageRequest(IntegrationChannel channel, String transactionSetOrFileName, String partnerId,
            String rawPayload) {}

    @PostMapping("/v1/integration/messages")
    public InboundIntegrationMessage submit(@RequestBody SubmitMessageRequest r) {
        return service.submitInboundMessage(new IntegrationServiceUseCase.SubmitInboundMessageInput(r.channel(),
                r.transactionSetOrFileName(), r.partnerId(), r.rawPayload(), actorContext.currentActorId())).message();
    }

    @GetMapping("/v1/integration/messages/{id}")
    public InboundIntegrationMessage get(@PathVariable String id) {
        return service.getInboundMessage(new IntegrationServiceUseCase.GetInboundMessageInput(id)).message();
    }

    @GetMapping("/v1/integration/dead-letters")
    public List<DeadLetterMessage> listDeadLetters() {
        return service.listDeadLetters(new IntegrationServiceUseCase.ListDeadLettersInput()).messages();
    }

    @PostMapping("/v1/integration/dead-letters/{id}/resolve")
    public DeadLetterMessage resolve(@PathVariable String id) {
        return service.resolveDeadLetter(new IntegrationServiceUseCase.ResolveDeadLetterInput(id,
                actorContext.currentActorId())).message();
    }

    @PostMapping("/v1/integration/dead-letters/{id}/replay")
    public DeadLetterMessage replay(@PathVariable String id) {
        return service.replayDeadLetter(new IntegrationServiceUseCase.ReplayDeadLetterInput(id,
                actorContext.currentActorId())).message();
    }

    @GetMapping("/v1/integration/events")
    public PageResult<OutboxEvent> getEvents(@RequestParam(required = false) Instant since,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return service.getEvents(new IntegrationServiceUseCase.GetEventsInput(since, page, size)).events();
    }

    @GetMapping("/v1/integration/health")
    public IntegrationServiceUseCase.HealthOutput getHealth() {
        return service.getHealth(new IntegrationServiceUseCase.HealthInput());
    }
}

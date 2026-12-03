package com.railcab.ims.integration;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.railcab.ims.audit.AuditRecorder;
import com.railcab.ims.common.NotFoundException;
import com.railcab.ims.common.PageResult;
import com.railcab.ims.enums.ImsEnums.IntegrationMessageStatus;

/** §5.13 Integrations (INT) — see {@link InboundIntegrationMessage} and {@link OutboxEvent} class comments for scope. */
@Service
public class IntegrationService implements IntegrationServiceUseCase {

    /** FR-INT-002: 30 days of replay from a chosen offset. */
    private static final int REPLAY_WINDOW_DAYS = 30;
    private static final int MAX_DEAD_LETTER_RETRIES = 5;

    private final InboundIntegrationMessageRepository messageRepository;
    private final DeadLetterMessageRepository deadLetterRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final AuditRecorder auditRecorder;

    public IntegrationService(InboundIntegrationMessageRepository messageRepository,
            DeadLetterMessageRepository deadLetterRepository, OutboxEventRepository outboxEventRepository,
            AuditRecorder auditRecorder) {
        this.messageRepository = messageRepository;
        this.deadLetterRepository = deadLetterRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.auditRecorder = auditRecorder;
    }

    @Override
    public MessageOutput submitInboundMessage(SubmitInboundMessageInput input) {
        Instant now = Instant.now();
        InboundIntegrationMessage message = InboundIntegrationMessage.builder()
                .id(UUID.randomUUID().toString())
                .channel(input.channel())
                .transactionSetOrFileName(input.transactionSetOrFileName())
                .partnerId(input.partnerId())
                .rawPayload(input.rawPayload())
                .receivedAt(now)
                .build();

        if (!StringUtils.hasText(input.rawPayload())) {
            InboundIntegrationMessage failed = message.toBuilder()
                    .status(IntegrationMessageStatus.FAILED)
                    .errorReason("Empty payload")
                    .processedAt(now)
                    .build();
            InboundIntegrationMessage saved = messageRepository.save(failed);
            deadLetterRepository.save(DeadLetterMessage.builder()
                    .id(UUID.randomUUID().toString())
                    .sourceInterface(input.channel() + ":" + input.transactionSetOrFileName())
                    .payload(input.rawPayload())
                    .errorReason("Empty payload")
                    .receivedAt(now)
                    .build());
            auditRecorder.record("InboundIntegrationMessage", saved.getId(), "RECEIVE_FAILED", input.actorId(), null,
                    "Empty payload", null);
            return new MessageOutput(saved);
        }

        // No real X12/CSV parsing exists (see class comment) — a well-formed, non-empty payload is
        // journaled and marked processed; a real mapping gateway would sit downstream of this.
        InboundIntegrationMessage processed = message.toBuilder()
                .status(IntegrationMessageStatus.PROCESSED)
                .processedAt(now)
                .build();
        InboundIntegrationMessage saved = messageRepository.save(processed);
        auditRecorder.record("InboundIntegrationMessage", saved.getId(), "RECEIVE", input.actorId(), null,
                input.channel() + ":" + input.transactionSetOrFileName(), null);
        return new MessageOutput(saved);
    }

    @Override
    public MessageOutput getInboundMessage(GetInboundMessageInput input) {
        return new MessageOutput(messageRepository.findById(input.id())
                .orElseThrow(() -> new NotFoundException("Inbound message " + input.id() + " not found")));
    }

    @Override
    public ListDeadLettersOutput listDeadLetters(ListDeadLettersInput input) {
        return new ListDeadLettersOutput(deadLetterRepository.findByResolvedFalse());
    }

    @Override
    public DeadLetterOutput resolveDeadLetter(ResolveDeadLetterInput input) {
        DeadLetterMessage message = find(input.id());
        DeadLetterMessage updated = message.toBuilder().resolved(true).build();
        DeadLetterMessage saved = deadLetterRepository.save(updated);
        auditRecorder.record("DeadLetterMessage", saved.getId(), "RESOLVE", input.actorId(), "unresolved", "resolved", null);
        return new DeadLetterOutput(saved);
    }

    @Override
    public DeadLetterOutput replayDeadLetter(ReplayDeadLetterInput input) {
        DeadLetterMessage message = find(input.id());
        if (message.getRetryCount() >= MAX_DEAD_LETTER_RETRIES) {
            throw new com.railcab.ims.common.BusinessRuleViolationException("FR-INT-007",
                    "Dead letter " + input.id() + " has exceeded the maximum retry count");
        }
        // No real downstream processor exists to retry against (see class comment) — replay here
        // just increments the retry count and resolves it, standing in for "successfully redelivered."
        DeadLetterMessage updated = message.toBuilder()
                .retryCount(message.getRetryCount() + 1)
                .resolved(true)
                .build();
        DeadLetterMessage saved = deadLetterRepository.save(updated);
        auditRecorder.record("DeadLetterMessage", saved.getId(), "REPLAY", input.actorId(), null,
                "retry " + saved.getRetryCount(), null);
        return new DeadLetterOutput(saved);
    }

    @Override
    public GetEventsOutput getEvents(GetEventsInput input) {
        Instant since = input.since() != null ? input.since() : Instant.now().minus(REPLAY_WINDOW_DAYS, java.time.temporal.ChronoUnit.DAYS);
        var page = outboxEventRepository.findByOccurredAtAfterOrderByOccurredAtAsc(since,
                PageRequest.of(input.page(), input.size()));
        return new GetEventsOutput(PageResult.from(page));
    }

    @Override
    public HealthOutput getHealth(HealthInput input) {
        Instant since = Instant.now().minus(REPLAY_WINDOW_DAYS, java.time.temporal.ChronoUnit.DAYS);
        long totalEvents = outboxEventRepository.countByOccurredAtAfter(since);
        long unresolvedDeadLetters = deadLetterRepository.countByResolvedFalse();
        long failedMessages = messageRepository.countByStatus(IntegrationMessageStatus.FAILED);
        List<OutboxEvent> oldest = outboxEventRepository.findOldest(1);
        Instant oldestAt = oldest.isEmpty() ? null : oldest.get(0).getOccurredAt();
        return new HealthOutput(totalEvents, unresolvedDeadLetters, failedMessages, oldestAt);
    }

    private DeadLetterMessage find(String id) {
        return deadLetterRepository.findById(id).orElseThrow(() -> new NotFoundException("Dead letter " + id + " not found"));
    }
}

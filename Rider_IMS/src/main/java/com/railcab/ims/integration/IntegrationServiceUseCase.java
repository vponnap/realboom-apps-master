package com.railcab.ims.integration;

import java.time.Instant;
import java.util.List;

import com.railcab.ims.common.PageResult;
import com.railcab.ims.enums.ImsEnums.IntegrationChannel;

public interface IntegrationServiceUseCase {

    record SubmitInboundMessageInput(IntegrationChannel channel, String transactionSetOrFileName, String partnerId,
                                      String rawPayload, String actorId) {}
    record MessageOutput(InboundIntegrationMessage message) {}
    MessageOutput submitInboundMessage(SubmitInboundMessageInput input);

    record GetInboundMessageInput(String id) {}
    MessageOutput getInboundMessage(GetInboundMessageInput input);

    record ListDeadLettersInput() {}
    record ListDeadLettersOutput(List<DeadLetterMessage> messages) {}
    ListDeadLettersOutput listDeadLetters(ListDeadLettersInput input);

    record ResolveDeadLetterInput(String id, String actorId) {}
    record DeadLetterOutput(DeadLetterMessage message) {}
    DeadLetterOutput resolveDeadLetter(ResolveDeadLetterInput input);

    record ReplayDeadLetterInput(String id, String actorId) {}
    DeadLetterOutput replayDeadLetter(ReplayDeadLetterInput input);

    record GetEventsInput(Instant since, int page, int size) {}
    record GetEventsOutput(PageResult<OutboxEvent> events) {}
    GetEventsOutput getEvents(GetEventsInput input);

    record HealthInput() {}
    record HealthOutput(long totalEventsLast30Days, long unresolvedDeadLetters, long failedInboundMessages,
                         Instant oldestUnreplayedEventAt) {}
    HealthOutput getHealth(HealthInput input);
}

package com.rider.rideservice.chat.service;

import com.rider.rideservice.chat.dto.ChatMessageDto;
import com.rider.rideservice.chat.entity.ChatEntryEntity;
import com.rider.rideservice.chat.entity.RideChatEntity;
import com.rider.rideservice.chat.repository.ChatEntryRepository;
import com.rider.rideservice.chat.repository.RideChatRepository;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.shared.exception.NotFoundException;
import com.rider.rideservice.websocket.WebSocketRelayPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Ride-scoped chat — send/fetch logic ported from the monolith's booking.chat.ChatService,
 * adapted in two ways:
 *
 * 1. Persistence: the monolith's RideChatRepositoryPort abstraction (with parallel Mongo and
 *    JPA adapters selected by a `rider.persistence.provider` property) is collapsed to a
 *    single, direct JPA implementation — this microservice always runs on Postgres, so the
 *    port/adapter indirection the monolith needed to support both backends at once is dead
 *    weight here.
 * 2. Ownership: the monolith trusted the client-supplied senderId/senderRole in the request
 *    body with no check that the caller was actually a participant in the ride. This service
 *    derives senderId/senderRole from the authenticated JWT principal (AuthPrincipal) and
 *    verifies the caller is the ride's own customerId or driverId before allowing a send or
 *    a read — stricter than the monolith by design (see class-level task notes / README).
 *
 * FCM push-notification fan-out (IRideNotificationService in the monolith) is intentionally
 * NOT ported — this microservice has no notification-service dependency; delivery is via the
 * STOMP topic only (/topic/rides/{rideId}/chat). Wiring a push channel is a follow-up once a
 * Notification service exists in this architecture (see README "Not owned").
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ChatService {

    private final RideChatRepository rideChatRepository;
    private final ChatEntryRepository chatEntryRepository;
    private final RideRequestRepository rideRequestRepository;
    private final WebSocketRelayPublisher webSocketRelayPublisher;

    /**
     * Saves the message and broadcasts it on /topic/rides/{rideId}/chat.
     * @throws NotFoundException if no ride exists with this id.
     * @throws org.springframework.security.access.AccessDeniedException if the caller is not
     *         a participant (customerId/driverId) in this ride — see {@link RideParticipantAccess}.
     */
    @Transactional
    public ChatMessageDto sendMessage(String rideId, AuthPrincipal principal, String message) {
        RideRequestEntity ride = loadRide(rideId);
        String senderRole = RideParticipantAccess.resolveRole(ride, principal, /* allowAdminReadOnly */ false);

        String msgId = UUID.randomUUID().toString();
        LocalDateTime now = LocalDateTime.now();

        RideChatEntity header = rideChatRepository.findById(rideId)
                .orElseGet(() -> RideChatEntity.builder().rideId(rideId).build());
        header.setLastUpdated(now);
        rideChatRepository.save(header);

        chatEntryRepository.save(ChatEntryEntity.builder()
                .rideId(rideId)
                .messageId(msgId)
                .senderId(principal.userId())
                .senderRole(senderRole)
                .message(message)
                .timestamp(now)
                .build());

        log.info("Chat message saved for rideId={} from senderId={} role={}", rideId, principal.userId(), senderRole);

        ChatMessageDto dto = new ChatMessageDto(msgId, rideId, principal.userId(), senderRole, message, now);
        webSocketRelayPublisher.relay("/topic/rides/" + rideId + "/chat", dto);
        return dto;
    }

    /**
     * Full message history for the ride, oldest-first.
     * @throws NotFoundException if no ride exists with this id.
     * @throws org.springframework.security.access.AccessDeniedException if the caller is
     *         neither a participant nor (unlike {@link #sendMessage}) an ADMIN.
     */
    @Transactional(readOnly = true)
    public List<ChatMessageDto> getMessages(String rideId, AuthPrincipal principal) {
        RideRequestEntity ride = loadRide(rideId);
        RideParticipantAccess.resolveRole(ride, principal, /* allowAdminReadOnly */ true);

        List<ChatMessageDto> messages = chatEntryRepository.findByRideIdOrderByTimestampAsc(rideId).stream()
                .sorted(Comparator.comparing(ChatEntryEntity::getTimestamp))
                .map(e -> new ChatMessageDto(e.getMessageId(), rideId, e.getSenderId(), e.getSenderRole(), e.getMessage(), e.getTimestamp()))
                .toList();
        log.info("Fetched {} chat messages for rideId={}", messages.size(), rideId);
        return messages;
    }

    private RideRequestEntity loadRide(String rideId) {
        return rideRequestRepository.findById(rideId)
                .orElseThrow(() -> new NotFoundException("Ride not found: " + rideId));
    }
}

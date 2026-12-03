package com.rider.rideservice.chat.service;

import com.rider.rideservice.chat.dto.ChatMessageDto;
import com.rider.rideservice.chat.entity.ChatEntryEntity;
import com.rider.rideservice.chat.entity.RideChatEntity;
import com.rider.rideservice.chat.repository.ChatEntryRepository;
import com.rider.rideservice.chat.repository.RideChatRepository;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.shared.exception.NotFoundException;
import com.rider.rideservice.websocket.WebSocketRelayPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ChatServiceTest {

    private RideChatRepository rideChatRepository;
    private ChatEntryRepository chatEntryRepository;
    private RideRequestRepository rideRequestRepository;
    private WebSocketRelayPublisher webSocketRelayPublisher;
    private ChatService chatService;

    private static final String RIDE_ID = "ride-1";
    private static final String CUSTOMER_ID = "cust-1";
    private static final String DRIVER_ID = "drv-1";

    @BeforeEach
    void setUp() {
        rideChatRepository = mock(RideChatRepository.class);
        chatEntryRepository = mock(ChatEntryRepository.class);
        rideRequestRepository = mock(RideRequestRepository.class);
        webSocketRelayPublisher = mock(WebSocketRelayPublisher.class);
        chatService = new ChatService(rideChatRepository, chatEntryRepository, rideRequestRepository, webSocketRelayPublisher);

        RideRequestEntity ride = RideRequestEntity.builder()
                .id(RIDE_ID)
                .customerId(CUSTOMER_ID)
                .driverId(DRIVER_ID)
                .status(RideStatus.RIDE_STARTED)
                .build();
        when(rideRequestRepository.findById(RIDE_ID)).thenReturn(Optional.of(ride));
        when(rideChatRepository.findById(RIDE_ID)).thenReturn(Optional.empty());
        when(rideChatRepository.save(any(RideChatEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(chatEntryRepository.save(any(ChatEntryEntity.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void sendMessage_rejectsNonParticipant() {
        AuthPrincipal stranger = new AuthPrincipal("someone-else", "CUSTOMER");
        assertThrows(AccessDeniedException.class,
                () -> chatService.sendMessage(RIDE_ID, stranger, "hello"));
        verifyNoInteractions(webSocketRelayPublisher);
        verify(chatEntryRepository, never()).save(any());
    }

    @Test
    void getMessages_rejectsNonParticipant() {
        AuthPrincipal stranger = new AuthPrincipal("someone-else", "DRIVER");
        assertThrows(AccessDeniedException.class,
                () -> chatService.getMessages(RIDE_ID, stranger));
    }

    @Test
    void sendMessage_unknownRide_throwsNotFound() {
        when(rideRequestRepository.findById("missing")).thenReturn(Optional.empty());
        AuthPrincipal customer = new AuthPrincipal(CUSTOMER_ID, "CUSTOMER");
        assertThrows(NotFoundException.class,
                () -> chatService.sendMessage("missing", customer, "hi"));
    }

    @Test
    void sendMessage_persistsAndPublishesForCustomer() {
        AuthPrincipal customer = new AuthPrincipal(CUSTOMER_ID, "CUSTOMER");

        ChatMessageDto dto = chatService.sendMessage(RIDE_ID, customer, "Hi, I'm here");

        assertEquals(RIDE_ID, dto.rideId());
        assertEquals(CUSTOMER_ID, dto.senderId());
        assertEquals("CUSTOMER", dto.senderRole());
        assertEquals("Hi, I'm here", dto.message());
        assertNotNull(dto.id());

        ArgumentCaptor<ChatEntryEntity> entryCaptor = ArgumentCaptor.forClass(ChatEntryEntity.class);
        verify(chatEntryRepository).save(entryCaptor.capture());
        assertEquals(RIDE_ID, entryCaptor.getValue().getRideId());
        assertEquals(CUSTOMER_ID, entryCaptor.getValue().getSenderId());

        verify(webSocketRelayPublisher).relay(eq("/topic/rides/" + RIDE_ID + "/chat"), eq(dto));
    }

    @Test
    void sendMessage_derivesDriverRoleFromRideOwnership() {
        AuthPrincipal driver = new AuthPrincipal(DRIVER_ID, "DRIVER");

        ChatMessageDto dto = chatService.sendMessage(RIDE_ID, driver, "On my way");

        assertEquals("DRIVER", dto.senderRole());
        assertEquals(DRIVER_ID, dto.senderId());
    }

    @Test
    void getMessages_returnsInTimestampOrder() {
        LocalDateTime t1 = LocalDateTime.now().minusMinutes(5);
        LocalDateTime t2 = LocalDateTime.now().minusMinutes(1);

        ChatEntryEntity earlier = ChatEntryEntity.builder()
                .id("e1").rideId(RIDE_ID).messageId("m1").senderId(CUSTOMER_ID).senderRole("CUSTOMER")
                .message("first").timestamp(t1).build();
        ChatEntryEntity later = ChatEntryEntity.builder()
                .id("e2").rideId(RIDE_ID).messageId("m2").senderId(DRIVER_ID).senderRole("DRIVER")
                .message("second").timestamp(t2).build();

        when(chatEntryRepository.findByRideIdOrderByTimestampAsc(RIDE_ID))
                .thenReturn(List.of(earlier, later));

        AuthPrincipal customer = new AuthPrincipal(CUSTOMER_ID, "CUSTOMER");
        List<ChatMessageDto> messages = chatService.getMessages(RIDE_ID, customer);

        assertEquals(2, messages.size());
        assertEquals("first", messages.get(0).message());
        assertEquals("second", messages.get(1).message());
    }

    @Test
    void getMessages_adminMayReadNonParticipantRide() {
        AuthPrincipal admin = new AuthPrincipal("ops-1", "ADMIN");
        when(chatEntryRepository.findByRideIdOrderByTimestampAsc(RIDE_ID)).thenReturn(List.of());

        assertDoesNotThrow(() -> chatService.getMessages(RIDE_ID, admin));
    }
}

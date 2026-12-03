package com.matrimonial.api.controller.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matrimonial.api.config.RestAccessDeniedHandler;
import com.matrimonial.api.config.RestAuthenticationEntryPoint;
import com.matrimonial.api.config.I18nConfig;
import com.matrimonial.api.service.config.SecurityPolicyService;
import com.matrimonial.api.config.CorsProperties;
import com.matrimonial.api.service.ratelimit.RateLimiterService;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.config.SecurityConfig;
import com.matrimonial.api.dto.ConversationResponse;
import com.matrimonial.api.dto.MessageResponse;
import com.matrimonial.api.dto.SendMessageRequest;
import com.matrimonial.api.exception.MessagingNotAllowedException;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.messaging.MessageAttachmentService;
import com.matrimonial.api.service.messaging.MessagingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MessagingController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class MessagingControllerTest {
    @MockBean
    private OperationalSettingsService operationalSettingsService;
    @MockBean
    private SecurityPolicyService securityPolicyService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private MessagingService messagingService;

    @MockBean
    private MessageAttachmentService messageAttachmentService;

    @MockBean
    private UamTokenVerifier tokenVerifier;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private UserSessionRepository userSessionRepository;



    @Test
    @WithMockUser(username = "user-1")
    void sendMessageReturnsCreated() throws Exception {
        SendMessageRequest request = new SendMessageRequest();
        request.setReceiverProfileId("profile-2");
        request.setContent("Hello");

        when(messagingService.sendMessage(eq("user-1"), any(SendMessageRequest.class))).thenReturn(
                MessageResponse.builder().id("msg-1").conversationId("conv-1").content("Hello").build());

        mockMvc.perform(post("/api/v1/matrimony/messages")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("msg-1"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void sendMessageReturnsForbiddenWhenNotAllowed() throws Exception {
        SendMessageRequest request = new SendMessageRequest();
        request.setReceiverProfileId("profile-2");
        request.setContent("Hello");

        when(messagingService.sendMessage(eq("user-1"), any(SendMessageRequest.class)))
                .thenThrow(new MessagingNotAllowedException());

        mockMvc.perform(post("/api/v1/matrimony/messages")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("MESSAGING_NOT_ALLOWED"));
    }

    @Test
    void sendMessageRequiresAuthentication() throws Exception {
        SendMessageRequest request = new SendMessageRequest();
        request.setReceiverProfileId("profile-2");
        request.setContent("Hello");

        mockMvc.perform(post("/api/v1/matrimony/messages")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHENTICATED"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void listConversationsReturnsResults() throws Exception {
        when(messagingService.listConversationsPage(eq("user-1"), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                ConversationResponse.builder().id("conv-1").otherProfileFullName("Bob").build())));

        mockMvc.perform(get("/api/v1/matrimony/conversations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].otherProfileFullName").value("Bob"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void listMessagesReturnsResults() throws Exception {
        when(messagingService.listMessagesPage(eq("user-1"), eq("conv-1"), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                MessageResponse.builder().id("msg-1").content("Hi").build())));

        mockMvc.perform(get("/api/v1/matrimony/conversations/conv-1/messages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].content").value("Hi"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void markAsReadReturnsNoContent() throws Exception {
        mockMvc.perform(post("/api/v1/matrimony/conversations/conv-1/read"))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(username = "user-1")
    void deleteMessageReturnsRedactedResponse() throws Exception {
        when(messagingService.deleteMessage("user-1", "msg-1")).thenReturn(
                MessageResponse.builder().id("msg-1").conversationId("conv-1").deleted(true).build());

        mockMvc.perform(delete("/api/v1/matrimony/messages/msg-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(true))
                .andExpect(jsonPath("$.content").doesNotExist());
    }
}

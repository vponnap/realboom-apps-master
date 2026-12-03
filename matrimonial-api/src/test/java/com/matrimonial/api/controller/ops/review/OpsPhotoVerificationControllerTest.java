package com.matrimonial.api.controller.ops.review;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matrimonial.api.config.RestAccessDeniedHandler;
import com.matrimonial.api.config.RestAuthenticationEntryPoint;
import com.matrimonial.api.config.I18nConfig;
import com.matrimonial.api.service.config.SecurityPolicyService;
import com.matrimonial.api.config.CorsProperties;
import com.matrimonial.api.config.SecurityConfig;
import com.matrimonial.api.dto.PhotoVerificationQueueItemResponse;
import com.matrimonial.api.dto.ReviewDecisionRequest;
import com.matrimonial.api.exception.PhotoNotFoundException;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.service.ops.PhotoVerificationService;
import com.matrimonial.api.service.ratelimit.RateLimiterService;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.storage.FileStorageService;
import com.matrimonial.api.service.storage.StoredFile;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OpsPhotoVerificationController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class OpsPhotoVerificationControllerTest {
    @MockBean
    private OperationalSettingsService operationalSettingsService;
    @MockBean
    private SecurityPolicyService securityPolicyService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private PhotoVerificationService photoVerificationService;

    @MockBean
    private FileStorageService fileStorageService;

    @MockBean
    private UamTokenVerifier tokenVerifier;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private UserSessionRepository userSessionRepository;



    @Test
    void queueRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/matrimony/ops/photos/verification-queue"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "ops-1")
    void queueReturnsItems() throws Exception {
        when(photoVerificationService.queue(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                PhotoVerificationQueueItemResponse.builder().photoId("photo-1").profileId("profile-1")
                        .profileFullName("Priya").contentType("image/jpeg").sizeBytes(1024)
                        .createdAt(Instant.now()).build())));

        mockMvc.perform(get("/api/v1/matrimony/ops/photos/verification-queue"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].photoId").value("photo-1"))
                .andExpect(jsonPath("$.content[0].profileFullName").value("Priya"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void getPhotoReturnsBytes() throws Exception {
        when(fileStorageService.retrieve("photo-1")).thenReturn(Optional.of(
                StoredFile.builder().content(new byte[] {1, 2, 3}).contentType("image/jpeg").build()));

        mockMvc.perform(get("/api/v1/matrimony/ops/photos/photo-1"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "ops-1")
    void getPhotoReturnsNotFoundForUnknownPhoto() throws Exception {
        when(fileStorageService.retrieve("missing")).thenThrow(new PhotoNotFoundException());

        mockMvc.perform(get("/api/v1/matrimony/ops/photos/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("PHOTO_NOT_FOUND"));
    }

    @Test
    @WithMockUser(username = "ops-1")
    void verifyReturnsNoContent() throws Exception {
        mockMvc.perform(post("/api/v1/matrimony/ops/photos/photo-1/verify"))
                .andExpect(status().isNoContent());

        verify(photoVerificationService).verify("ops-1", "photo-1");
    }

    @Test
    @WithMockUser(username = "ops-1")
    void rejectReturnsNoContent() throws Exception {
        ReviewDecisionRequest request = new ReviewDecisionRequest();
        request.setNotes("Inappropriate content");

        mockMvc.perform(post("/api/v1/matrimony/ops/photos/photo-1/reject")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNoContent());

        verify(photoVerificationService).reject(eq("photo-1"), eq("Inappropriate content"));
    }
}

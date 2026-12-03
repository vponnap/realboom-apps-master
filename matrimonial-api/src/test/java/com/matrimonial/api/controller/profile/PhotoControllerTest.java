package com.matrimonial.api.controller.profile;

import com.matrimonial.api.exception.InvalidPhotoException;
import com.matrimonial.api.exception.PhotoNotFoundException;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.profile.ProfilePhotoService;
import com.matrimonial.api.service.storage.StoredFile;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.matrimonial.api.config.RestAccessDeniedHandler;
import com.matrimonial.api.config.RestAuthenticationEntryPoint;
import com.matrimonial.api.config.I18nConfig;
import com.matrimonial.api.service.config.SecurityPolicyService;
import com.matrimonial.api.config.CorsProperties;
import com.matrimonial.api.service.ratelimit.RateLimiterService;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.config.SecurityConfig;

@WebMvcTest(PhotoController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class PhotoControllerTest {
    @MockBean
    private com.matrimonial.api.service.ratelimit.BrowseRateLimiter browseRateLimiter;

    @MockBean
    private com.matrimonial.api.service.profile.PhotoDuplicateService photoDuplicateService;

    @MockBean
    private com.matrimonial.api.service.profile.ProfileService photoProfileService;

    @MockBean
    private OperationalSettingsService operationalSettingsService;
    @MockBean
    private SecurityPolicyService securityPolicyService;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ProfilePhotoService profilePhotoService;

    @MockBean
    private UamTokenVerifier tokenVerifier;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private UserSessionRepository userSessionRepository;



    @Test
    @WithMockUser(username = "user-1")
    void uploadPhotoReturnsCreated() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "photo.jpg", "image/jpeg", "fake-bytes".getBytes());

        when(profilePhotoService.uploadPhoto(eq("user-1"), any())).thenReturn("media-1");

        mockMvc.perform(multipart("/api/v1/matrimony/profiles/me/photos").file(file))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.photoId").value("media-1"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void uploadPhotoReturnsBadRequestForInvalidPhoto() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "doc.pdf", "application/pdf", "fake".getBytes());

        when(profilePhotoService.uploadPhoto(eq("user-1"), any()))
                .thenThrow(new InvalidPhotoException("Only JPEG, PNG, or WEBP images are allowed", "INVALID_PHOTO.unsupportedType"));

        mockMvc.perform(multipart("/api/v1/matrimony/profiles/me/photos").file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_PHOTO"));
    }

    @Test
    @WithMockUser(username = "user-2")
    void getPhotoReturnsImageBytes() throws Exception {
        when(profilePhotoService.getPhoto("user-2", "profile-1", "media-1"))
                .thenReturn(StoredFile.builder().content("fake-bytes".getBytes()).contentType("image/jpeg").build());

        mockMvc.perform(get("/api/v1/matrimony/profiles/profile-1/photos/media-1"))
                .andExpect(status().isOk());
    }

    @Test
    void getPhotoRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/matrimony/profiles/profile-1/photos/media-1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "user-2")
    void getPhotoReturnsNotFoundWhenMissing() throws Exception {
        when(profilePhotoService.getPhoto("user-2", "profile-1", "missing")).thenThrow(new PhotoNotFoundException());

        mockMvc.perform(get("/api/v1/matrimony/profiles/profile-1/photos/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("PHOTO_NOT_FOUND"));
    }

    @Test
    @WithMockUser(username = "user-3")
    void deletePhotoReturnsNoContent() throws Exception {
        mockMvc.perform(delete("/api/v1/matrimony/profiles/me/photos/media-1"))
                .andExpect(status().isNoContent());
    }
}

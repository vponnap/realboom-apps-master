package com.matrimonial.api.repository.document;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "phone_otps")
public class PhoneOtpDocument {
    @Id
    private String id;

    @Indexed(unique = true)
    @NotBlank
    private String userId;

    @NotBlank
    private String phoneNumber;

    @NotBlank
    private String code;

    @NotNull
    private Instant expiresAt;

    private boolean used;

    @NotNull
    private Instant createdAt;
}

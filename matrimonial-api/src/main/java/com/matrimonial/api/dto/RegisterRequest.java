package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisterRequest {

    @NotBlank(message = "{validation.registerRequest.email.notBlank}")
    @Email(message = "{validation.registerRequest.email.invalid}")
    private String email;

    @NotBlank(message = "{validation.registerRequest.password.notBlank}")
    @Size(min = 8, message = "{validation.registerRequest.password.size}")
    private String password;

    private String referralCode;

    /**
     * Optional - defaults to EN when omitted. Drives the language of async content
     * (verification email, future push notifications) for this account, see User.preferredLanguage.
     */
    private DomainEnums.Language preferredLanguage;
}

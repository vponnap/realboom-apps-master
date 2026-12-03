package com.matrimonial.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class SubmitSuccessStoryRequest {

    @NotBlank(message = "{validation.successStory.partnerProfileId.notBlank}")
    private String partnerProfileId;

    @NotBlank(message = "{validation.successStory.title.notBlank}")
    @Size(max = 200)
    private String title;

    @NotBlank(message = "{validation.successStory.story.notBlank}")
    @Size(max = 5000)
    private String story;
}

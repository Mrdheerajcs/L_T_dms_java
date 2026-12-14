package com.dmsBackend.response;


import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class HelpFeedbackRequest {

    @NotBlank
    private String pageKey;

    private Long topicId;

    @NotBlank
    private String rating;

    private String comment;
}

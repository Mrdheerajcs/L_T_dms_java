package com.dmsBackend.response;

import lombok.Data;

import java.util.List;



@Data
public class HelpResponse {

    private String pageKey;
    private String pageTitle;
    private String description;

    private List<TopicResponse> topics;
    private List<TourStepResponse> tourSteps;

    @Data
    public static class TopicResponse {

        private Long id;
        private String title;
        private String content;
        private String category;
    }

    @Data
    public static class TourStepResponse {

        private String targetSelector;
        private String title;
        private String description;
        private Integer stepOrder;
    }
}

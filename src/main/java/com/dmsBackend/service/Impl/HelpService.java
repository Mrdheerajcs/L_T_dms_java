package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.*;
import com.dmsBackend.repository.*;
import com.dmsBackend.response.HelpResponse;
import com.dmsBackend.utils.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HelpService {

    private final HelpPageRepository pageRepository;
    private final HelpTopicRepository topicRepository;
    private final HelpTourStepRepository tourStepRepository;
    private final HelpFeedbackRepository feedbackRepository;
    private final CurrentUser currentUser;

    public HelpResponse getPageHelp(String pageKey, Long roleId) {

        HelpPage page = pageRepository
                .findByPageKeyAndIsActiveTrue(pageKey)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Help content not found"));

        HelpResponse response = new HelpResponse();
        response.setPageKey(page.getPageKey());
        response.setPageTitle(page.getPageTitle());
        response.setDescription(page.getDescription());

        // Topics for this role
        List<HelpTopic> topics =
                topicRepository.findTopicsByPageAndRole(page.getId(), roleId);

        response.setTopics(topics.stream().map(topic -> {
            HelpResponse.TopicResponse dto = new HelpResponse.TopicResponse();
            dto.setId(topic.getId());
            dto.setTitle(topic.getTitle());
            dto.setContent(topic.getContent());
            dto.setCategory(topic.getCategory());
            return dto;
        }).toList());

        // Tour steps for this role
        List<HelpTourStep> steps =
                tourStepRepository.findByPage_IdAndRoleIdOrderByStepOrder(
                        page.getId(), roleId);

        response.setTourSteps(steps.stream().map(step -> {
            HelpResponse.TourStepResponse dto = new HelpResponse.TourStepResponse();
            dto.setTargetSelector(step.getTargetSelector());
            dto.setTitle(step.getTitle());
            dto.setDescription(step.getDescription());
            dto.setStepOrder(step.getStepOrder());
            return dto;
        }).toList());

        return response;
    }

    @Transactional
    public void saveFeedback(String pageKey, Long topicId, String rating, String comment) {

        HelpFeedback feedback = new HelpFeedback();
        feedback.setPageKey(pageKey);
        feedback.setRating(rating);
        feedback.setComment(comment);
        feedback.setEmpId(currentUser.getCurrentEmployeeOrThrow().getId().longValue());

        if (topicId != null) {
            HelpTopic topic = topicRepository.findById(topicId)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND, "Help topic not found"));
            feedback.setTopic(topic);
        }

        feedbackRepository.save(feedback);
    }
}
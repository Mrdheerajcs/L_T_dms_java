package com.dmsBackend.controller;

import com.dmsBackend.response.HelpFeedbackRequest;
import com.dmsBackend.response.HelpResponse;
import com.dmsBackend.service.Impl.HelpService;
import com.dmsBackend.utils.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;


@RestController
@RequestMapping("/api/help")
@RequiredArgsConstructor
public class HelpController {

    private final HelpService helpService;
    private final CurrentUser currentUser;

    @GetMapping("/{pageKey}")
    public ResponseEntity<HelpResponse> getHelp(@PathVariable String pageKey) {

        var emp = currentUser.getCurrentEmployeeOrThrow();

        if (emp.getRole() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No role assigned");
        }

        Long roleId = emp.getRole().getId().longValue();

        return ResponseEntity.ok(helpService.getPageHelp(pageKey, roleId));
    }

    @PostMapping("/feedback")
    public ResponseEntity<String> saveFeedback(
            @Valid @RequestBody HelpFeedbackRequest request) {

        helpService.saveFeedback(
                request.getPageKey(),
                request.getTopicId(),
                request.getRating(),
                request.getComment());

        return ResponseEntity.status(HttpStatus.CREATED)
                .body("Feedback submitted successfully");
    }
}
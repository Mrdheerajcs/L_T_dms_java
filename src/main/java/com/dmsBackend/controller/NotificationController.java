package com.dmsBackend.controller;

import com.dmsBackend.response.NotificationDTO;
import com.dmsBackend.response.ApiResponse;
import com.dmsBackend.service.NotificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/notifications")
public class NotificationController {

    @Autowired
    private NotificationService notificationService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<NotificationDTO>>> getUserNotifications(
            @RequestParam Integer employeeId) {
        try {
            List<NotificationDTO> notifications = notificationService.getUserNotifications(employeeId);

            ApiResponse<List<NotificationDTO>> response = new ApiResponse<>();
            response.setResponse(notifications);
            response.setStatus(HttpStatus.OK.value());
            response.setMessage("Notifications retrieved successfully");

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            e.printStackTrace();

            ApiResponse<List<NotificationDTO>> errorResponse = new ApiResponse<>();
            errorResponse.setResponse(null);
            errorResponse.setStatus(HttpStatus.INTERNAL_SERVER_ERROR.value());
            errorResponse.setMessage("Failed to retrieve notifications");

            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
        }
    }

    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getUnreadCount(
            @RequestParam Integer employeeId,
            @RequestHeader("Role") String role) {
        try {
            Map<String, Long> counts = notificationService.getUnreadCount(employeeId, role);

            ApiResponse<Map<String, Long>> response = new ApiResponse<>();
            response.setResponse(counts);
            response.setStatus(HttpStatus.OK.value());
            response.setMessage("Unread count retrieved successfully");

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            e.printStackTrace();

            ApiResponse<Map<String, Long>> errorResponse = new ApiResponse<>();
            errorResponse.setResponse(Collections.emptyMap());
            errorResponse.setStatus(HttpStatus.INTERNAL_SERVER_ERROR.value());
            errorResponse.setMessage("Failed to retrieve unread count: " + e.getMessage());

            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
        }
    }

    @PutMapping("/{id}/read")
    public ResponseEntity<ApiResponse<Void>> markAsRead(@PathVariable Long id) {
        try {
            notificationService.markAsRead(id);

            ApiResponse<Void> response = new ApiResponse<>();
            response.setResponse(null);
            response.setStatus(HttpStatus.OK.value());
            response.setMessage("Notification marked as read successfully");

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            e.printStackTrace();

            ApiResponse<Void> errorResponse = new ApiResponse<>();
            errorResponse.setResponse(null);
            errorResponse.setStatus(HttpStatus.INTERNAL_SERVER_ERROR.value());
            errorResponse.setMessage("Failed to mark notification as read");

            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
        }
    }
}

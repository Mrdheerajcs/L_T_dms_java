package com.dmsBackend.controller;

import com.dmsBackend.response.DashboardResponse;
import com.dmsBackend.service.DashboardService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    @Autowired
    private DashboardService dashboardService;

    /**
     * Fetch dashboard statistics for the given employee ID.
     *
     * @param employeeId the ID of the employee.
     * @return a response entity containing the dashboard data.
     */
    @GetMapping("getAllCount/{employeeId}")
    public ResponseEntity<DashboardResponse> getDashboardData(@PathVariable String employeeId) {
        try {
            DashboardResponse dashboardResponse = dashboardService.getAllUsers(employeeId);
            return ResponseEntity.ok(dashboardResponse);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(null);
        } catch (RuntimeException e) {
            return ResponseEntity.status(404).body(null);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(null);
        }
    }
}

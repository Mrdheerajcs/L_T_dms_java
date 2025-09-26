package com.dmsBackend.controller;

import com.dmsBackend.entity.Employee;
import com.dmsBackend.entity.WaitingRoom;
import com.dmsBackend.repository.WaitingRoomRepository;
import com.dmsBackend.response.ApiResponse;
import com.dmsBackend.utils.ResponseUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/home")
//@CrossOrigin("https://happytyagi.github.io/DmsFrontend/")
public class HomeController {

    private final WaitingRoomRepository waitingRoomRepository;

    public HomeController(WaitingRoomRepository waitingRoomRepository) {
        this.waitingRoomRepository = waitingRoomRepository;
    }

    @GetMapping("/welcome")
    public ResponseEntity<?> home(HttpSession session) {
        Employee employee = (Employee) session.getAttribute("employee");
        if (employee != null) {
            return ResponseEntity.ok("Welcome " + employee.getEmail());
        } else {
            return ResponseEntity.status(401).body("Unauthorized");
        }
    }

    @GetMapping("/getallwaitingroom")
    public ResponseEntity<ApiResponse<List<WaitingRoom>>> getAllDocuments() {
        List<WaitingRoom> docs = waitingRoomRepository.findAll();

        ApiResponse<List<WaitingRoom>> response =
                ResponseUtils.createSuccessResponse(docs, new TypeReference<List<WaitingRoom>>() {});

        return ResponseEntity.ok(response);
    }


}

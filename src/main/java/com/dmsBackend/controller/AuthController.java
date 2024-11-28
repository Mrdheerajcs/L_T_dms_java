package com.dmsBackend.controller;

import com.dmsBackend.entity.Employee;
import com.dmsBackend.entity.RoleMaster;
import com.dmsBackend.security.EmailService;
import com.dmsBackend.security.JwtUtil;
import com.dmsBackend.security.OtpService;
import com.dmsBackend.service.EmployeeService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.*;

import java.util.stream.Collectors;

@RestController
@RequestMapping("/auth")
//@CrossOrigin("*")
public class AuthController {

    private static final Logger logger = LoggerFactory.getLogger(AuthController.class);

    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private OtpService otpService;

    @Autowired
    private EmailService emailService;

    @Autowired
    private EmployeeService employeeService;

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody @Valid AuthRequest authRequest) {
        logger.info("User {} is attempting to login.", authRequest.getEmail());

        // Check for null or empty email
        if (authRequest.getEmail() == null || authRequest.getEmail().trim().isEmpty()) {
            return ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
                    .body(new ErrorResponse("Email cannot be empty"));
        }

        // Check for null or empty password
        if (authRequest.getPassword() == null || authRequest.getPassword().trim().isEmpty()) {
            return ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
                    .body(new ErrorResponse("Password cannot be empty"));
        }

        try {
            // Check if the employee exists
            Employee employee = employeeService.findByEmail(authRequest.getEmail());

            // If employee doesn't exist, return email incorrect message
            if (employee == null) {
                logger.error("Login attempt with non-existent email: {}", authRequest.getEmail());
                return ResponseEntity
                        .status(HttpStatus.UNAUTHORIZED)
                        .body(new ErrorResponse("Email is incorrect"));
            }

            // Attempt authentication
            try {
                Authentication authentication = authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(authRequest.getEmail(), authRequest.getPassword())
                );
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (BadCredentialsException e) {
                // If authentication fails, return password incorrect message
                logger.error("Bad credentials for user {}", authRequest.getEmail());
                return ResponseEntity
                        .status(HttpStatus.UNAUTHORIZED)
                        .body(new ErrorResponse("Password is incorrect"));
            }

            try {
                Authentication authentication = authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(authRequest.getEmail(), authRequest.getPassword())
                );
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (BadCredentialsException e) {
                // If authentication fails, return generic invalid credentials message
                logger.error("Invalid credentials for user {}", authRequest.getEmail());
                return ResponseEntity
                        .status(HttpStatus.UNAUTHORIZED)
                        .body(new ErrorResponse("Invalid email or password. Please try again."));
            }

            // Check if the employee is active
            if (!employee.isActive()) {
                logger.warn("Login attempt by inactive employee: {}", authRequest.getEmail());
                return ResponseEntity
                        .status(HttpStatus.FORBIDDEN)
                        .body(new ErrorResponse("Your account is currently inactive. Please contact administrator."));
            }

            // Check if the employee has roles assigned
            if (employee.getRole() == null) {
                logger.error("Login attempt by employee with no role: {}", authRequest.getEmail());
                return ResponseEntity
                        .status(HttpStatus.FORBIDDEN)
                        .body(new ErrorResponse("No role assigned. Contact system administrator."));
            }

            // Get the employee's primary role
            RoleMaster primaryRole = employee.getRole();
            String role = primaryRole != null ? primaryRole.getRole() : "Unknown";

            if ("Unknown".equals(role)) {
                logger.error("Login attempt by employee with unknown role: {}", authRequest.getEmail());
                return ResponseEntity
                        .status(HttpStatus.FORBIDDEN)
                        .body(new ErrorResponse("Role not found. Contact system administrator."));
            }

            // Send OTP for login as part of 2FA
            return sendOtpForLogin(employee, authRequest.getEmail(), role);

        } catch (Exception e) {
            logger.error("Unexpected error during login attempt: {}", e.getMessage());
            return ResponseEntity
                    .status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse( "user not found "));
        }
    }

    class ErrorResponse {
        private String message;
        private String details; // Optional additional details

        // Constructor with just message
        public ErrorResponse(String message) {
            this.message = message;
        }

        // Constructor with message and details
        public ErrorResponse(String message, String details) {
            this.message = message;
            this.details = details;
        }

        public String getMessage() {
            return message;
        }

        public void setMessage(String message) {
            this.message = message;
        }

        public String getDetails() {
            return details;
        }

        public void setDetails(String details) {
            this.details = details;
        }
    }

    @PostMapping("/verifyOtp")
    public ResponseEntity<?> verifyOtp(@RequestBody @Valid OtpRequest otpRequest) {
        // Validate the OTP entered by the employee
        boolean isValid = otpService.validateOtp(otpRequest.getEmail(), otpRequest.getOtp());

        if (!isValid) {
            return createErrorResponse("Invalid OTP.");
        }

        // Fetch employee details after OTP validation
        Employee employee = employeeService.findByEmail(otpRequest.getEmail());

        RoleMaster role = employee.getRole();

        if (role == null) {
            return createErrorResponse("Employee's role not found.");
        }

        String roles = role.getRole(); // Get the role name

        if (roles.isEmpty()) {
            return createErrorResponse("Employee's role is empty.");
        }


        // Generate a JWT token with the employee's email, roles, name, and ID
        String token = jwtUtil.generateToken(employee.getEmail(), roles, employee.getName(), employee.getId());

        // Clear OTP after successful validation
        otpService.clearOtp(otpRequest.getEmail());

        // Return the JWT token and employee details to the frontend
        return ResponseEntity.ok(new AuthResponse(token, "OTP verified successfully.", roles, employee.getName(), employee.getId()));
    }

    // Helper method to handle OTP sending logic
    private ResponseEntity<?> sendOtpForLogin(Employee employee, String email, String roles) {
        // Generate OTP
        String otp = otpService.generateOtp(email);

        // Send OTP via email
        emailService.sendOtp(email, otp,employee);

        String message = "OTP sent to email for roles: " + roles;

        // Return a response to the frontend with a success message
        return ResponseEntity.ok(new AuthResponse(null, message, roles, employee.getName(), employee.getId()));
    }

    // Centralized error response method
    private ResponseEntity<ApiResponse> createErrorResponse(String message) {
        return ResponseEntity.badRequest().body(new ApiResponse("error", message, null));
    }

    // DTO classes

    public static class AuthRequest {
        @jakarta.validation.constraints.Email
        @jakarta.validation.constraints.NotBlank
        private String email;

        @jakarta.validation.constraints.NotBlank
        private String password;

        // Getters and Setters
        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }

    public static class OtpRequest {
        @jakarta.validation.constraints.Email
        @jakarta.validation.constraints.NotBlank
        private String email;

        @jakarta.validation.constraints.NotBlank
        private String otp;

        // Getters and Setters
        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }

        public String getOtp() {
            return otp;
        }

        public void setOtp(String otp) {
            this.otp = otp;
        }
    }

    public static class AuthResponse {
        private String token;
        private String message;
        private String roles;
        private String name;
        private Integer id;

        public AuthResponse(String token, String message, String roles, String name, Integer id) {
            this.token = token;
            this.message = message;
            this.roles = roles;
            this.name = name;
            this.id = id;
        }

        // Getters and Setters
        public String getToken() {
            return token;
        }

        public void setToken(String token) {
            this.token = token;
        }

        public String getMessage() {
            return message;
        }

        public void setMessage(String message) {
            this.message = message;
        }

        public String getRoles() {
            return roles;
        }

        public void setRoles(String roles) {
            this.roles = roles;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public Integer getId() {
            return id;
        }

        public void setId(Integer id) {
            this.id = id;
        }
    }
}

package com.dmsBackend.controller;

import com.dmsBackend.entity.Employee;
import com.dmsBackend.response.DocumentsAuditLogRequest;
import com.dmsBackend.security.JwtUtil;
import com.dmsBackend.security.OtpService;
import com.dmsBackend.service.DocumentsAuditLogService;
import com.dmsBackend.service.EmployeeService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.json.JSONObject;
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
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;


@RestController
@RequestMapping("/auth")
public class AuthController {

    private static final Logger logger = LoggerFactory.getLogger(AuthController.class);

    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private OtpService otpService;

    @Autowired
    private EmployeeService employeeService;

    @Autowired
    private DocumentsAuditLogService documentsAuditLogService;


    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody @Valid AuthRequest authRequest,HttpServletRequest request) {
        logger.info("User {} is attempting to login.", authRequest.getEmail());

        if (authRequest.getEmail() == null || authRequest.getEmail().trim().isEmpty()) {
            return buildErrorResponse(HttpStatus.BAD_REQUEST, "Email cannot be empty");
        }
        if (authRequest.getPassword() == null || authRequest.getPassword().trim().isEmpty()) {
            return buildErrorResponse(HttpStatus.BAD_REQUEST, "Password cannot be empty");
        }

        try {
            Employee employee = employeeService.findByEmail(authRequest.getEmail());
            if (employee == null) {
                logger.warn("Login attempt with non-existent email: {}", authRequest.getEmail());
                return buildErrorResponse(HttpStatus.UNAUTHORIZED, "Invalid email or password");
            }

            Authentication authentication;
            try {
                authentication = authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(authRequest.getEmail(), authRequest.getPassword())
                );
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (BadCredentialsException e) {
                logger.warn("Invalid credentials for user {}", authRequest.getEmail());
                return buildErrorResponse(HttpStatus.UNAUTHORIZED, "Invalid email or password");
            }

            if (!employee.isActive()) {
                logger.warn("Login attempt by inactive employee: {}", authRequest.getEmail());
                return buildErrorResponse(HttpStatus.FORBIDDEN, "Your account is inactive. Contact the administrator.");
            }

            String role = employee.getRole() != null ? employee.getRole().getRole() : null;
            if (role == null || role.isEmpty() || "Unknown".equalsIgnoreCase(role)) {
                logger.error("Invalid role for user: {}", authRequest.getEmail());
                return buildErrorResponse(HttpStatus.FORBIDDEN, "Role not valid. Contact the administrator.");
            }

            saveAuditLog(employee, "LoginPage", "User Login", "Success", authRequest, request);
            return sendOtpForLogin(employee, authRequest.getEmail(), role);



        } catch (Exception e) {
            logger.error("Unexpected error during login attempt: {}", e.getMessage(), e);
            return buildErrorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred. Please try again.");
        }
    }

    @PostMapping("/verifyOtp")
    public ResponseEntity<?> verifyOtp(@RequestBody @Valid OtpRequest otpRequest) {
        try {
            String email = otpRequest.getEmail();
            String otp = otpRequest.getOtp();
            String sessionId = otpService.getSessionId(email);

            if (sessionId == null) {
                return createErrorResponse("OTP session expired or not found.");
            }

            String uri = "https://2factor.in/API/V1/999a2629-21e1-11ec-a13b-0200cd936042/SMS/VERIFY/"
                    + sessionId + "/" + otp;

            HttpResponse<String> response = Unirest.post(uri)
                    .header("content-type", "application/x-www-form-urlencoded").asString();

            JSONObject json = new JSONObject(response.getBody());
            String status = json.getString("Status");

            if (!status.equalsIgnoreCase("Success")) {
                return createErrorResponse("Invalid OTP.");
            }

            otpService.clearSessionId(email);

            Employee employee = employeeService.findByEmail(email);
            if (employee == null) return createErrorResponse("Employee not found.");
            String roles = employee.getRole().getRole();

            String token = jwtUtil.generateToken(employee.getEmail(), roles, employee.getName(), employee.getId());

            return ResponseEntity.ok(new AuthResponse(token, "OTP verified successfully.", roles,employee.getRole().getId(), employee.getName(), employee.getId()));
        } catch (Exception e) {
            e.printStackTrace();
            return createErrorResponse("Unable to verify OTP. Please try again.");
        }
    }


    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotPassword(@RequestBody @Valid ForgotPasswordRequest request) {
        logger.info("Forgot password request for identifier: {}", request.getIdentifier());

        try {
            if (request.getIdentifier() == null || request.getIdentifier().trim().isEmpty()) {
                return buildErrorResponse(HttpStatus.BAD_REQUEST, "Email or mobile number is required");
            }

            Optional<Employee> optionalEmployee = employeeService.findByEmailOrMobile(request.getIdentifier());

            if (optionalEmployee.isEmpty()) {
                return buildErrorResponse(HttpStatus.NOT_FOUND, "You are not registered with this email or mobile.");
            }

            Employee employee = optionalEmployee.get();

            if (!employee.isActive()) {
                return buildErrorResponse(HttpStatus.FORBIDDEN, "Your account is inactive. Please contact the administrator.");
            }

            boolean isEmail = request.getIdentifier().contains("@");

            if (isEmail) {
                return sendOtpViaEmail(employee, request.getIdentifier());
            } else {
                return sendOtpViaSms(employee, request.getIdentifier());
            }

        } catch (Exception e) {
            logger.error("Error in forgot password: {}", e.getMessage(), e);
            return buildErrorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "An error occurred. Please try again.");
        }
    }

    private ResponseEntity<?> sendOtpViaSms(Employee employee, String identifier) {
        try {
            String mobile = employee.getMobile();

            String uri = "https://2factor.in/API/V1/999a2629-21e1-11ec-a13b-0200cd936042/SMS/"
                    + mobile + "/AUTOGEN/DMSLOGIN";

            HttpResponse<String> response = Unirest.post(uri).asString();
            JSONObject jsonObject = new JSONObject(response.getBody());

            if (!jsonObject.getString("Status").equalsIgnoreCase("Success")) {
                return buildErrorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to send OTP.");
            }

            String sessionId = jsonObject.getString("Details");
            otpService.storeForgotPasswordSession(identifier, sessionId, employee.getEmail());

            return ResponseEntity.ok(new AuthResponse(null, "OTP sent to your registered mobile number.", null, null,null, null));

        } catch (Exception e) {
            logger.error("Error sending SMS OTP: {}", e.getMessage(), e);
            return buildErrorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to send OTP.");
        }
    }

    private ResponseEntity<?> sendOtpViaEmail(Employee employee, String identifier) {
        // For now, redirect to SMS since you're using 2Factor for SMS
        // If the identifier is email, use the mobile number for OTP
        return sendOtpViaSms(employee, identifier);
    }

    @PostMapping("/verify-forgot-password-otp")
    public ResponseEntity<?> verifyForgotPasswordOtp(@RequestBody @Valid VerifyResetOtpRequest request) {
        try {
            String identifier = request.getIdentifier();
            String otp = request.getOtp();
            String sessionId = otpService.getForgotPasswordSessionId(identifier);

            if (sessionId == null) {
                return createErrorResponse("OTP session expired or not found.");
            }

            // Verify OTP with 2Factor API
            String uri = "https://2factor.in/API/V1/999a2629-21e1-11ec-a13b-0200cd936042/SMS/VERIFY/"
                    + sessionId + "/" + otp;

            HttpResponse<String> response = Unirest.post(uri)
                    .header("content-type", "application/x-www-form-urlencoded").asString();

            JSONObject json = new JSONObject(response.getBody());
            String status = json.getString("Status");

            if (!status.equalsIgnoreCase("Success")) {
                return createErrorResponse("Invalid OTP.");
            }

            // OTP verified successfully
            String userEmail = otpService.getForgotPasswordUserEmail(identifier);

            return ResponseEntity.ok(new AuthResponse(null, "OTP verified successfully. You can now reset your password.", null, null,null, null));

        } catch (Exception e) {
            logger.error("Error verifying forgot password OTP: {}", e.getMessage(), e);
            return createErrorResponse("Unable to verify OTP. Please try again.");
        }
    }

    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@RequestBody @Valid ResetPasswordRequest request) {
        try {
            String identifier = request.getIdentifier();
            String otp = request.getOtp();
            String newPassword = request.getNewPassword();
            String confirmPassword = request.getConfirmPassword();

            // Validate passwords match
            if (!newPassword.equals(confirmPassword)) {
                return buildErrorResponse(HttpStatus.BAD_REQUEST, "Passwords do not match.");
            }

            // Validate password strength (you can add more validation)
            if (newPassword.length() < 6) {
                return buildErrorResponse(HttpStatus.BAD_REQUEST, "Password must be at least 6 characters long.");
            }

            // Verify OTP again for security
            String sessionId = otpService.getForgotPasswordSessionId(identifier);
            if (sessionId == null) {
                return createErrorResponse("Session expired. Please request a new OTP.");
            }

            String uri = "https://2factor.in/API/V1/999a2629-21e1-11ec-a13b-0200cd936042/SMS/VERIFY/"
                    + sessionId + "/" + otp;

            HttpResponse<String> response = Unirest.post(uri)
                    .header("content-type", "application/x-www-form-urlencoded").asString();

            JSONObject json = new JSONObject(response.getBody());
            String status = json.getString("Status");

            if (!status.equalsIgnoreCase("Success")) {
                return createErrorResponse("Invalid OTP.");
            }

            // Get user email and reset password
            String userEmail = otpService.getForgotPasswordUserEmail(identifier);
            employeeService.resetPassword(userEmail, newPassword);

            // Clear the session
            otpService.clearForgotPasswordSession(identifier);

            return ResponseEntity.ok(new AuthResponse(null, "Password reset successfully.", null, null,null, null));

        } catch (Exception e) {
            logger.error("Error resetting password: {}", e.getMessage(), e);
            return createErrorResponse("Unable to reset password. Please try again.");
        }
    }


    private void saveAuditLog(Employee employee,
                              String formName,
                              String activity,
                              String status,
                              AuthRequest authRequest,
                              HttpServletRequest request) {
        try {
            // ✅ Detect client IP
            String ipAddress = getClientIp(request);

            DocumentsAuditLogRequest logRequest = new DocumentsAuditLogRequest();
            logRequest.setFormName(formName);
            logRequest.setActivity(activity);
            logRequest.setStatus(status);
            logRequest.setIpAddress(ipAddress);
            logRequest.setLoginAt(LocalDateTime.now());

            // If employee is null (wrong email), at least log attempted email
            if (employee == null) {
                logRequest.setDetailsJson(Map.of("email", authRequest.getEmail()));
            } else {
                logRequest.setDetailsJson(Map.of(
                        "email", employee.getEmail(),
                        "role", employee.getRole() != null ? employee.getRole().getRole() : "N/A"
                ));
            }

            documentsAuditLogService.createLog(logRequest);

        } catch (Exception ex) {
            logger.error("Failed to save audit log: {}", ex.getMessage());
        }
    }

    private String getClientIp(HttpServletRequest request) {
        String ip = null;

        // 1. Check proxy headers (important in production)
        String[] headers = {
                "X-Forwarded-For",
                "Proxy-Client-IP",
                "WL-Proxy-Client-IP",
                "HTTP_X_FORWARDED_FOR",
                "HTTP_X_FORWARDED",
                "HTTP_X_CLUSTER_CLIENT_IP",
                "HTTP_CLIENT_IP",
                "HTTP_FORWARDED_FOR",
                "HTTP_FORWARDED",
                "HTTP_VIA",
                "REMOTE_ADDR"
        };

        for (String header : headers) {
            String value = request.getHeader(header);
            if (value != null && !value.isEmpty() && !"unknown".equalsIgnoreCase(value)) {
                // X-Forwarded-For can contain multiple IPs (client, proxy1, proxy2,...)
                ip = value.split(",")[0].trim();
                break;
            }
        }

        // 2. Fallback to direct remote address
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }

        // 3. Normalize localhost IPv6 → IPv4
        if ("0:0:0:0:0:0:0:1".equals(ip) || "::1".equals(ip)) {
            ip = "127.0.0.1 (localhost)";
        }

        return ip;
    }













//    ===================================================================================================




    private ResponseEntity<?> sendOtpForLogin(Employee employee, String email, String roles) {
        Long mobile = Long.valueOf(employee.getMobile()); // Make sure this field exists in your Employee entity

        try {
            String uri = "https://2factor.in/API/V1/999a2629-21e1-11ec-a13b-0200cd936042/SMS/"
                    + mobile + "/AUTOGEN/DMSLOGIN";

            HttpResponse<String> response = Unirest.post(uri).asString();
            JSONObject jsonObject = new JSONObject(response.getBody());

            if (!jsonObject.getString("Status").equalsIgnoreCase("Success")) {
                return buildErrorResponse(HttpStatus.UNAUTHORIZED, "Failed to send OTP.");
            }

            String sessionId = jsonObject.getString("Details");

            otpService.storeSessionId(email, sessionId);

            return ResponseEntity.ok(new AuthResponse(null, "OTP sent to registered mobile number.", roles,employee.getRole().getId(), employee.getName(), employee.getId()));
        } catch (Exception e) {
            e.printStackTrace();
            return buildErrorResponse(HttpStatus.UNAUTHORIZED, "Unable to send OTP.");
        }
    }

    private ResponseEntity<?> buildErrorResponse(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(new ErrorResponse(message));
    }

    private ResponseEntity<ApiResponse> createErrorResponse(String message) {
        return ResponseEntity.badRequest().body(new ApiResponse("error", message, null));
    }

    // DTOs

    public static class ForgotPasswordRequest {
        @jakarta.validation.constraints.NotBlank
        private String identifier; // Can be email or mobile

        public String getIdentifier() { return identifier; }
        public void setIdentifier(String identifier) { this.identifier = identifier; }
    }

    public static class VerifyResetOtpRequest {
        @jakarta.validation.constraints.NotBlank
        private String identifier;

        @jakarta.validation.constraints.NotBlank
        private String otp;

        public String getIdentifier() { return identifier; }
        public void setIdentifier(String identifier) { this.identifier = identifier; }
        public String getOtp() { return otp; }
        public void setOtp(String otp) { this.otp = otp; }
    }

    public static class ResetPasswordRequest {
        @jakarta.validation.constraints.NotBlank
        private String identifier;

        @jakarta.validation.constraints.NotBlank
        private String otp;

        @jakarta.validation.constraints.NotBlank
        private String newPassword;

        @jakarta.validation.constraints.NotBlank
        private String confirmPassword;

        public String getIdentifier() { return identifier; }
        public void setIdentifier(String identifier) { this.identifier = identifier; }
        public String getOtp() { return otp; }
        public void setOtp(String otp) { this.otp = otp; }
        public String getNewPassword() { return newPassword; }
        public void setNewPassword(String newPassword) { this.newPassword = newPassword; }
        public String getConfirmPassword() { return confirmPassword; }
        public void setConfirmPassword(String confirmPassword) { this.confirmPassword = confirmPassword; }
    }

    public static class AuthRequest {
        @jakarta.validation.constraints.Email
        @jakarta.validation.constraints.NotBlank
        private String email;

        @jakarta.validation.constraints.NotBlank
        private String password;

        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
        public String getPassword() { return password; }
        public void setPassword(String password) { this.password = password; }
    }

    public static class OtpRequest {
        @jakarta.validation.constraints.Email
        @jakarta.validation.constraints.NotBlank
        private String email;

        @jakarta.validation.constraints.NotBlank
        private String otp;

        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
        public String getOtp() { return otp; }
        public void setOtp(String otp) { this.otp = otp; }
    }

    public static class AuthResponse {
        private String token;
        private String message;
        private String roles;

        private Integer currRoleId;

        private String name;
        private Integer id;

        public AuthResponse(String token, String message, String roles, Integer currRoleId, String name, Integer id) {
            this.token = token;
            this.message = message;
            this.roles = roles;
            this.currRoleId = currRoleId;
            this.name = name;
            this.id = id;
        }

        public String getToken() { return token; }
        public void setToken(String token) { this.token = token; }
        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
        public String getRoles() { return roles; }

        public Integer getCurrRoleId(){return currRoleId; }
        public void setRoles(String roles) { this.roles = roles; }

        public void setCurrRoleId(Integer roleId){this.currRoleId=currRoleId;}
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public Integer getId() { return id; }
        public void setId(Integer id) { this.id = id; }
    }

    public static class ErrorResponse {
        private String message;

        public ErrorResponse(String message) {
            this.message = message;
        }

        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
    }

    public static class ApiResponse {
        private String status;
        private String message;
        private Object data;

        public ApiResponse(String status, String message, Object data) {
            this.status = status;
            this.message = message;
            this.data = data;
        }

        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
        public Object getData() { return data; }
        public void setData(Object data) { this.data = data; }
    }
}

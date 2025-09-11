package com.dmsBackend.controller;

import com.dmsBackend.entity.Employee;
import com.dmsBackend.payloads.ApiResponse;
import com.dmsBackend.payloads.Helper;
import com.dmsBackend.repository.EmployeeRepository;
import com.dmsBackend.service.EmployeeService;
import com.dmsBackend.service.NotificationService;
import com.dmsBackend.service.RoleMasterService;
import com.dmsBackend.utils.AuditLogUtil;
import com.dmsBackend.utils.ResponseUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import com.dmsBackend.response.MessageResponse;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/register")
//@CrossOrigin("https://happytyagi.github.io/DmsFrontend/")
public class RegisterController {

    @Autowired
    private EmployeeService employeeService;

    @Autowired
    private PasswordEncoder passwordEncode;

    @Autowired
    private RoleMasterService roleMasterService;

    @Autowired
    private  EmployeeRepository employeeRepository;

    @Autowired
    private JavaMailSender mailSender;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private AuditLogUtil auditLogUtil;

//    @PostMapping("/newRegister")
//    public ResponseEntity<ApiResponse> registerUser(@RequestBody Employee employee) {
//        String generatedPassword = generatePassword(employee.getName(), employee.getMobile());
//
//        if (employee.getEmail() == null || employee.getEmail().isEmpty()) {
//            return ResponseEntity.badRequest().body(new ApiResponse("Email must not be null or empty.", false));
//        }
//
//        if (employee.getName() == null || employee.getName().isEmpty()) {
//            return ResponseEntity.badRequest().body(new ApiResponse("Name must not be null or empty.", false));
//        }
//
//        if (employee.getMobile() == null || employee.getMobile().isEmpty()) {
//            return ResponseEntity.badRequest().body(new ApiResponse("Mobile number must not be null or empty.", false));
//        }
//
//        employee.setPassword(passwordEncoder.encode(generatedPassword));
//
//        employee.setCreatedOn(Helper.getCurrentTimeStamp());
//        employee.setUpdatedOn(Helper.getCurrentTimeStamp());
//
//        try {
//            employee.setRole(null);
//            Employee savedEmployee = employeeService.save(employee);
//
//            try {
//                sendPasswordEmail(employee.getEmail(), generatedPassword);
//            } catch (MailException e) {
//                // Handle email failure (optional)
//                return ResponseEntity.ok(new ApiResponse("Employee registered, but email sending failed.", true));
//            }
//
//            return ResponseEntity.ok(new ApiResponse("Employee registered successfully, roles not assigned.", true));
//
//        } catch (RuntimeException e) {
//            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ApiResponse(e.getMessage(), false));
//
//        } catch (Exception e) {
//            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
//                    .body(new ApiResponse("Error registering employee: " + e.getMessage(), false));
//        }
//    }


    @PostMapping("/save")
    @Transactional
    public ResponseEntity<?> saveEmployee(@RequestBody Employee employee) {
        try {
            // Generate and encode password
            String generatedPassword = generatePassword(employee.getName(), employee.getMobile());
            employee.setPassword(generatedPassword);

            employee.setActive(false);

            // Get the current logged-in admin user
            User currentUser = (User) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
            Employee currentEmployee = employeeService.findByEmail(currentUser.getUsername());

            if (currentEmployee == null) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Current user not found");
            }

            // Set creator and timestamps

            // Save employee without role
            Employee savedEmployee = employeeService.save(employee);

            // Send email with the generated password
            sendPasswordEmail(employee.getEmail(), generatedPassword);

            return ResponseEntity.ok(savedEmployee);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error saving employee: " + e.getMessage());
        }
    }



//    @PostMapping("/create")
//    @Transactional
//    public ResponseEntity<?> createEmployee(@Valid @RequestBody Employee employee, BindingResult result) {
//        try {
//            // Validate input fields
//            if (result.hasErrors()) {
//                List<String> errors = result.getFieldErrors().stream()
//                        .map(err -> err.getField() + ": " + err.getDefaultMessage())
//                        .collect(Collectors.toList());
//                return ResponseEntity.badRequest().body("Validation errors: " + errors);
//            }
//
//            // Generate and encode password
//            String generatedPassword = generatePassword(employee.getName(), employee.getMobile());
//            employee.setPassword(generatedPassword);
//
//            // Get the current logged-in admin user
//            Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
//            if (!(principal instanceof User)) {
//                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
//                        .body("Unauthorized: No logged-in user found.");
//            }
//
//            User currentUser = (User) principal;
//            Employee currentEmployee = employeeService.findByEmail(currentUser.getUsername());
//
//            if (currentEmployee == null) {
//                return ResponseEntity.status(HttpStatus.FORBIDDEN)
//                        .body("Unauthorized: Current user is not authorized to create employees.");
//            }
//
//            // Set creator and timestamps
//            employee.setCreatedBy(currentEmployee);
//
//            employee.setCreatedOn(new Timestamp(System.currentTimeMillis()));
//
//            // Save employee
//            Employee savedEmployee = employeeService.create(employee);
//
//            // Send email with the generated password
//            sendPasswordEmail(employee.getEmail(), generatedPassword);
//
//            return ResponseEntity.ok("Employee created successfully with ID: " + savedEmployee.getId());
//        } catch (DataIntegrityViolationException e) {
//            // Handle duplicate email exception
//            if (e.getMessage().contains("unique_email")) { // Adjust based on your DB exception message
//                return ResponseEntity.status(HttpStatus.CONFLICT)
//                        .body("Error: Email '" + employee.getEmail() + "' is already in use.");
//            }
//            return ResponseEntity.status(HttpStatus.CONFLICT)
//                    .body("Error: Duplicate entry detected. Please check the input data.");
//        } catch (Exception e) {
//            // Handle generic exceptions
//            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
//                    .body("An unexpected error occurred: " + e.getMessage());
//        }
//    }

    @PostMapping("/create")
    @Transactional
    public ResponseEntity<ApiResponse> createEmployee(
            @Valid @RequestBody Employee employee,
            BindingResult result,
            HttpServletRequest request) {
        try {
            if (employeeRepository.existsByEmail(employee.getEmail())) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(
                        new ApiResponse("An employee with the email address " + employee.getEmail() + " already exists. Please use a different email address.", false)
                );
            }

            if (employeeRepository.existsByMobile(employee.getMobile())) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(
                        new ApiResponse("An employee with the mobile number " + employee.getMobile() + " already exists. Please use a different mobile number.", false)
                );
            }

            // Validate input fields
            if (result.hasErrors()) {
                String errors = result.getFieldErrors().stream()
                        .map(err -> err.getField() + ": " + err.getDefaultMessage())
                        .collect(Collectors.joining(", "));
                return ResponseEntity.badRequest().body(new ApiResponse("Validation errors: " + errors, false));
            }

            // Generate and encode password
            String generatedPassword = generatePassword(employee.getName(), employee.getMobile());
            employee.setPassword(generatedPassword);

            // Get the current logged-in admin user
            Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
            if (!(principal instanceof User)) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(
                        new ApiResponse("Unauthorized access. Please log in.", false)
                );
            }

            User currentUser = (User) principal;
            Employee currentEmployee = employeeService.findByEmail(currentUser.getUsername());

            if (currentEmployee == null) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(
                        new ApiResponse("You do not have permission to create employees.", false)
                );
            }

            // Set creator and timestamps
            employee.setCreatedBy(currentEmployee);
            employee.setCreatedOn(new Timestamp(System.currentTimeMillis()));

            // Save employee
            Employee savedEmployee = employeeService.create(employee);

            // Send notification to department admins
            notificationService.createNewEmployeeNotification(savedEmployee);

            // Send email with the generated password
            sendPasswordEmail(employee.getEmail(), generatedPassword);

            // 🔹 Audit log for CREATE
            Map<String, Object> detailsJson = Map.of(
                    "name", savedEmployee.getName(),
                    "email", savedEmployee.getEmail(),
                    "mobile", savedEmployee.getMobile(),
                    "branch", savedEmployee.getBranch() != null ? savedEmployee.getBranch().getName() : null,
                    "department", savedEmployee.getDepartment() != null ? savedEmployee.getDepartment().getName() : null

            );

            auditLogUtil.logAction(
                    currentEmployee,                  // who performed
                    "Users",
                    "Create",                         // action
                    "Success",                        // status
                    savedEmployee.getId(),            // entityId
                    savedEmployee.getName(),          // entityName
                    savedEmployee.getId(),            // uniqueId (for employees keep id)
                    detailsJson,                      // details
                    request
            );

            return ResponseEntity.ok(new ApiResponse("Employee created successfully.", true));
        } catch (DataIntegrityViolationException e) {
            String errorMessage = "An entry with these details already exists. Please check and try again.";
            if (e.getMessage().contains("email")) {
                errorMessage = "This email address is already registered. Please use a different email.";
            } else if (e.getMessage().contains("mobile")) {
                errorMessage = "This mobile number is already in use. Please use a different mobile number.";
            }
            return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiResponse(errorMessage, false));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(
                    new ApiResponse("We encountered an issue while processing your request. Please try again later.", false)
            );
        }
    }


    private String generatePassword(String username, String mobile) {
        String usernamePrefix = username.length() >= 4 ? username.substring(0, 4).toUpperCase() : username.toUpperCase();
        String mobileSuffix = mobile.length() >= 4 ? mobile.substring(mobile.length() - 4) : mobile;
        return usernamePrefix + mobileSuffix;
    }

    private void sendPasswordEmail(String email, String password) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(email);
        message.setSubject("Your New Account Details");
        message.setText("Dear Employee,\n\nYour account has been created. Here are your login details:\n\n" +
                "Email: " + email + "\n" +
                "Password: " + password + "\n\n" +
                "Please login after your role is assigned."+
                "Please change your password after logging in.\n\n" +
                "Best regards,\nCompany Team");
        mailSender.send(message);
    }
}
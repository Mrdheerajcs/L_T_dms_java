package com.dmsBackend.controller;

import com.dmsBackend.entity.*;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.payloads.ApiResponse;
import com.dmsBackend.payloads.Helper;
import com.dmsBackend.repository.EmployeeRepository;
import com.dmsBackend.response.*;
import com.dmsBackend.security.EmailService;
import com.dmsBackend.service.*;
import com.dmsBackend.utils.AuditLogUtil;
import com.dmsBackend.utils.ResponseUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.parameters.P;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;


@RestController
@RequestMapping("/employee")
//@CrossOrigin("https://happytyagi.github.io/DmsFrontend/")
public class EmployeeController {

    private final EmployeeService employeeService;
    private final RoleMasterService roleService;
    private final BranchMasterService branchService;
    private final PasswordEncoder passwordEncoder;
    private final JavaMailSender mailSender;
    private  EmployeeRoleService employeeRoleService;
    //private final RoleMasterService roleMasterService;
    @Autowired
    private RoleMasterService roleMasterService;

    @Autowired
    private DepartmentMasterService departmentMasterService;

    @Autowired
    private EmailService emailService;

    @Lazy
    @Autowired
    private NotificationService notificationService;

    public EmployeeController(
            EmployeeService employeeService,
            RoleMasterService roleService,
            BranchMasterService branchService,
            PasswordEncoder passwordEncoder,
            JavaMailSender mailSender) {
        this.employeeService = employeeService;
        this.roleService = roleService;
        this.branchService = branchService;
        this.passwordEncoder = passwordEncoder;
        this.mailSender = mailSender;
        this.roleMasterService = roleMasterService;
    }

    @Autowired
    EmployeeRepository employeeRepository;
    @Autowired
    AuditLogUtil auditLogUtil;


    @PutMapping("/update/{id}")
    @Transactional
    public ResponseEntity<?> updateEmployee(
            @PathVariable Integer id,
            @RequestBody Employee employeeDetails,
            HttpServletRequest request) {
        try {
            // ✅ Get the current authenticated user
            User currentUser = (User) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
            Employee currentEmployee = employeeService.findByEmail(currentUser.getUsername());

            if (currentEmployee == null) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Current user not found");
            }

            // ✅ Fetch existing employee (before update) to capture old data
            Optional<Employee> existingOpt = employeeRepository.findById(id);
            if (existingOpt.isEmpty()) {
                // 🔴 Audit failure log
                auditLogUtil.logAction(
                        currentEmployee,
                        "EmployeePage",
                        "Update",
                        "Failure",
                        id,
                        null,
                        id,
                        Map.of("error", "Employee not found"),
                        request
                );
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Employee not found");
            }

            Employee existingEmployee = existingOpt.get();

            // ✅ Capture previous data
            Map<String, Object> previousData = Map.of(
                    "name", existingEmployee.getName(),
                    "email", existingEmployee.getEmail(),
                    "mobile", existingEmployee.getMobile(),
                    "branch", existingEmployee.getBranch() != null ? existingEmployee.getBranch().getName() : null,
                    "department", existingEmployee.getDepartment() != null ? existingEmployee.getDepartment().getName() : null
            );

            // ✅ Call service to update the employee details
            com.dmsBackend.response.ApiResponse<Employee> apiResponse = employeeService.updateEmployeeDetails(
                    id,
                    employeeDetails.getName(),
                    employeeDetails.getEmail(),
                    employeeDetails.getMobile(),
                    employeeDetails.getBranch() != null ? employeeDetails.getBranch().getId() : null,
                    employeeDetails.getDepartment() != null ? employeeDetails.getDepartment().getId() : null
            );

            // If update fails
            if (apiResponse.getStatus() != HttpStatus.OK.value()) {
                // 🔴 Audit failure log
                auditLogUtil.logAction(
                        currentEmployee,
                        "EmployeePage",
                        "Update",
                        "Failure",
                        id,
                        existingEmployee.getName(),
                        id,
                        previousData,
                        request
                );
                return ResponseEntity.status(apiResponse.getStatus())
                        .body(apiResponse.getMessage());
            }

            // ✅ Audit success log
            auditLogUtil.logAction(
                    currentEmployee,
                    "EmployeePage",
                    "Update",
                    "Success",
                    id,
                    apiResponse.getResponse().getName(),
                    id,
                    previousData,
                    request
            );

            // ✅ Send email (non-transactional)
            try {
                emailService.sendUpdateNotification(apiResponse.getResponse());
            } catch (Exception emailException) {
                emailException.printStackTrace(); // log but don’t rollback
            }

            return ResponseEntity.ok(apiResponse.getResponse());

        } catch (Exception e) {
            e.printStackTrace();

            // 🔴 Audit error log
            auditLogUtil.logAction(
                    null,
                    "Users",
                    "Update",
                    "Error",
                    id,
                    null,
                    id,
                    Map.of("exception", e.getMessage()),
                    request
            );

            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error updating employee: " + e.getMessage());
        }
    }


    @DeleteMapping("/delete/{id}")
    public ResponseEntity<ApiResponse> deleteByIdEmployee(@PathVariable Integer id) {
        try {
            employeeService.deleteByIdEmployee(id);
            return ResponseEntity.ok(new ApiResponse("Employee deleted successfully.", true));
        } catch (ResourceNotFoundException e) {
            return ResponseEntity.badRequest().body(new ApiResponse(e.getMessage(), false));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(new ApiResponse("Error deleting employee: " + e.getMessage(), false));
        }
    }

    @GetMapping("/findAll")
    public ResponseEntity<List<EmployeeDTO>> findAllEmployee() {
        List<Employee> allEmployees = employeeService.findAllEmployee();
        List<EmployeeDTO> employeeDTOs = allEmployees.stream()
                .map(employeeService::mapToDTO) // Calls updated mapToDTO
                .toList();
        return ResponseEntity.ok(employeeDTOs);
    }


    @GetMapping("/findById/{id}")
    public ResponseEntity<Employee> findByIdEmployee(@PathVariable Integer id) {
        Employee employee = employeeService.findById(id);
        return ResponseEntity.ok(employee);
    }

    @PutMapping("/updateStatus/{id}")
    public ResponseEntity<ApiResponse> updateEmployeeStatus(@PathVariable Integer id, @RequestBody Boolean isActive,HttpServletRequest request) {
        employeeService.updateEmployeeStatus(id, isActive,request);
        return ResponseEntity.ok(new ApiResponse("Employee status updated successfully.", true));
    }

    //update role
//    @PutMapping("/employee/{identifier}/role")
//    public ResponseEntity<?> updateEmployeeRole(@PathVariable String identifier, @RequestBody Map<String, String> requestBody) {
//        String roleName = requestBody.get("roleName");
//
//        if (roleName == null || roleName.isEmpty()) {
//            return ResponseEntity.badRequest().body("Role name must not be null or empty.");
//        }
//
//        try {
//            // Find the role by name and get its ID
//            Integer roleId = roleService.findRoleByName(roleName)
//                    .orElseThrow(() -> new ResourceNotFoundException("Invalid role name: " + roleName))
//                    .getId();
//
//            Employee updatedEmployee;
//
//            // Check if the identifier is a valid integer (ID) or an email
//            if (identifier.matches("\\d+")) {
//                // Identifier is a numeric ID
//                Integer employeeId = Integer.parseInt(identifier);
//                employeeService.updateEmployeeRoleById(employeeId, roleId);
//                updatedEmployee = employeeService.findById(employeeId); // Get updated employee details
//            } else {
//                // Identifier is an email
//                employeeService.updateEmployeeRoleByEmail(identifier, roleId);
//                updatedEmployee = employeeService.findByEmail(identifier); // Get updated employee details
//            }
//
//            notifyUserRole(updatedEmployee.getEmail(), roleName);
//            return ResponseEntity.ok("Role updated successfully.");
//        } catch (ResourceNotFoundException e) {
//            return ResponseEntity.badRequest().body("Error updating role: " + e.getMessage());
//        } catch (Exception e) {
//            return ResponseEntity.status(500).body("Error updating role: " + e.getMessage());
//        }
//    }



    @PutMapping("/{identifier}/role")
    public ResponseEntity<?> updateEmployeeRole(
            @PathVariable String identifier,
            @RequestBody Map<String, String> requestBody,
            HttpServletRequest request
    ) {
        String roleName = requestBody.get("roleName");

        // Validate the role name
        if (roleName == null || roleName.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Role name must not be null or empty"));
        }

        try {
            // Update employee role
            Integer employeeId = Integer.parseInt(identifier);
            Employee updatedEmployee = employeeService.updateEmployeeRoleByName(employeeId, roleName,request);

            // Notify the user of the role change
            notifyUserRole(updatedEmployee.getEmail(), roleName);



            return ResponseEntity.ok(
                    Map.of("message", "Role updated successfully for employee with identifier: " + identifier)
            );
        } catch (ResourceNotFoundException e) {
            return ResponseEntity.status(404)
                    .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(500)
                    .body(Map.of("error", "An unexpected error occurred while updating the role: " + e.getMessage()));
        }
    }
    //find by role name
    @GetMapping("/role/{roleName}")
    public ResponseEntity<List<Employee>> getEmployeesByRole(@PathVariable String roleName) {
        List<Employee> employees = employeeService.findEmployeesByRole(roleName);
        return new ResponseEntity<>(employees, HttpStatus.OK);
    }

    @GetMapping("/status-count-by-year")
    public ResponseEntity<List<StatusCountByYearDto>> getStatusCountsByYear() {
        List<StatusCountByYearDto> result = employeeService.getStatusCountsPerYear();
        return ResponseEntity.ok(result);
    }

    @GetMapping("/role-null/{id}")
    public ResponseEntity<List<Employee>> getEmployeesByRoleIsNullById(@PathVariable Integer id) {
        List<Employee> employees = employeeService.getEmployeesByRoleIsNullById(id);
        if (employees.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(employees);
        }
        return ResponseEntity.ok(employees);
    }

    @GetMapping("/branch/{branchId}")
    public ResponseEntity<List<EmployeeDTO>> findEmployeesByBranch(@PathVariable Integer branchId) {
        // Fetch the BranchMaster entity using the provided branchId
        BranchMaster branch = branchService.findByIdBran(branchId);

        if (branch == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(null);
        }

        // Fetch employees by branch and map to DTOs
        List<EmployeeDTO> employeeDTOs = employeeService.findEmployeesByBranch(branch);

        return ResponseEntity.ok(employeeDTOs);
    }



    @GetMapping("/role-is-null")
    public ResponseEntity<List<Employee>> getEmployeesByRoleIsNull() {
        List<Employee> employees = employeeService.getEmployeesByRoleIsNull();
        return ResponseEntity.ok(employees);
    }

    @GetMapping("/role-not-null")
    public ResponseEntity<List<Employee>> getAllWithoutNullRole() {
        List<Employee> employees = employeeService.getAllWithoutNullRole();
        return ResponseEntity.ok(employees);
    }

//    @GetMapping("/role-not-null/dep/{depId}")
//    public ResponseEntity<List<Employee>> findAllByRoleIsNotNullAndDepartment(@PathVariable Long depId) {
//        try {
//            // Fetch the DepartmentMaster by ID using the department service
//            DepartmentMaster department = departmentService.findById(depId);
//
//            // Fetch employees where the role is not null and they belong to the specified department
//            List<Employee> employees = employeeService.findAllByRoleIsNotNullAndDepartment(department);
//
//            // Return the list of employees
//            return ResponseEntity.ok(employees);
//        } catch (Exception e) {
//            // Handle exceptions and return an appropriate error response
//            e.printStackTrace();
//            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(null);
//        }
//    }

    @GetMapping("/role-not-null/branch/{branchId}")
    public ResponseEntity<List<Employee>> findAllByRoleIsNotNullAndBranch(@PathVariable BranchMaster branchId) {
        List<Employee> employees = employeeService.findAllByRoleIsNotNullAndBranch(branchId);
        return ResponseEntity.ok(employees);
    }

//    @GetMapping("/pending-by-branch")
//    public ResponseEntity<?> getPendingEmployeesByCurrentUserBranch() {
//        try {
//            // Get the current authenticated user
//            User currentUser = (User) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
//            Employee currentEmployee = employeeService.findByEmail(currentUser.getUsername());
//
//            if (currentEmployee == null) {
//                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Current user not found");
//            }
//
//            // Check if the current user has the ADMIN role
//            boolean isAdmin = currentUser.getAuthorities().stream()
//                    .anyMatch(authority -> authority.getAuthority().equals("ADMIN"));
//
//            List<Employee> pendingEmployees;
//            if (isAdmin) {
//                // Admin can view pending employees from all branches
//                pendingEmployees = employeeService.findEmployeesWithNullRole();
//            } else if (currentEmployee.getBranch() != null) {
//                // Non-admin users can only view pending employees from their own branch
//                pendingEmployees = employeeService.findEmployeesWithNullRoleByBranch(currentEmployee.getBranch());
//            } else {
//                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Current user's branch not found");
//            }
//
//            return ResponseEntity.ok(pendingEmployees);
//        } catch (Exception e) {
//            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error fetching pending employees: " + e.getMessage());
//        }
//    }

    @GetMapping("/pending-by-branch")
    public ResponseEntity<?> getPendingEmployeesByCurrentUserBranch() {
        try {
            User currentUser = (User) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
            Employee currentEmployee = employeeService.findByEmail(currentUser.getUsername());

            if (currentEmployee == null) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Current user not found");
            }

            boolean isAdmin = currentUser.getAuthorities().stream()
                    .anyMatch(authority -> authority.getAuthority().equals("ADMIN"));

            List<Employee> pendingEmployees;
            if (isAdmin) {
                pendingEmployees = employeeService.findEmployeesWithNullRole();
            } else if (currentEmployee.getBranch() != null) {
                pendingEmployees = employeeService.findEmployeesWithNullRoleByBranch(currentEmployee.getBranch());
            } else {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Current user's branch not found");
            }

            // Map entities to DTOs
            List<EmployeeDTO> employeeDTOs = pendingEmployees.stream()
                    .map(employeeService::mapToDTO)
                    .toList();

            return ResponseEntity.ok(employeeDTOs);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error fetching pending employees: " + e.getMessage());
        }
    }



    @GetMapping("/pending-by-department")
    public ResponseEntity<?> getPendingEmployeesByCurrentUserDepartment() {
        try {
            // Get the current authenticated user
            User currentUser = (User) SecurityContextHolder.getContext()
                    .getAuthentication().getPrincipal();
            Employee currentEmployee = employeeService.findByEmail(currentUser.getUsername());

            if (currentEmployee == null) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body("Current user not found");
            }

            // Check if the current user has the ADMIN role
            boolean isAdmin = currentUser.getAuthorities().stream()
                    .anyMatch(authority -> authority.getAuthority().equals("ADMIN"));

            List<Employee> pendingEmployees;
            if (isAdmin) {
                // Admin can view pending employees from all departments
                pendingEmployees = employeeService.findEmployeesWithNullRole();
            } else if (currentEmployee.getDepartment() != null) {
                // Non-admin users can only view pending employees from their own department
                pendingEmployees = employeeService.findEmployeesWithNullRoleByDepartment(
                        currentEmployee.getDepartment()
                );
            } else {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body("Current user's department not found");
            }

//            return ResponseEntity.ok(pendingEmployees);

            List<EmployeeDTO> employeeDTOs = pendingEmployees.stream()
                    .map(employeeService::mapToDTO)
                    .toList();

            return ResponseEntity.ok(employeeDTOs);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error fetching pending employees: " + e.getMessage());
        }
    }



    //===========================role msg=============
    private void notifyUserRole(String email, String roleName) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(email);
        message.setSubject("Role Assignment Notification");
        message.setText("Dear Employee,\n\n" +
                "We are pleased to inform you that your role has been successfully updated.\n\n" +
                "Assigned Role: " + roleName + "\n\n" +
                "Please log in to your account to review your updated role. For security purposes, we recommend changing your password after your next login.\n\n" +
                "Best regards,\n" +
                "The Company Team");

        // Try to send the email and handle any failures
        try {
            mailSender.send(message);
        } catch (Exception e) {
            System.err.println("Error: Failed to send email notification to " + email + ". " + e.getMessage());
        }
    }

    @GetMapping("/department/{departmentId}")
    public ResponseEntity<com.dmsBackend.response.ApiResponse<List<EmployeeDTO>>> getEmployeesByDepartment(@PathVariable("departmentId") DepartmentMaster department) {
        com.dmsBackend.response.ApiResponse<List<EmployeeDTO>> employees = employeeService.findEmployeesByDepartment(department);

        if (employees.equals(null)) {
            return ResponseEntity.noContent().build();
        }

        return ResponseEntity.ok(employees);
    }

    @GetMapping("/employeeCreateby/{empId}")
    public ResponseEntity<com.dmsBackend.response.ApiResponse<List<Employee>>> getEmployeeByCreatedBy(
            @PathVariable("empId") Integer empId) {
        Employee employee = employeeService.findById(empId); // Ensure this method exists in your service
        if (employee == null) {
            throw new IllegalArgumentException("Employee with ID " + empId + " not found.");
        }
        com.dmsBackend.response.ApiResponse<List<Employee>> response = employeeService.findEmployeeByCreatedByEmp(employee);
        return ResponseEntity.ok(response);
    }



    @PostMapping("report/filter")
    public ResponseEntity<com.dmsBackend.response.ApiResponse<FileResponse>> getFilteredEmployees(
            @RequestBody EmployeeFilterRequest employeeFilterRequest) {
        com.dmsBackend.response.ApiResponse<FileResponse> apiResponse = employeeService.getFilteredEmployeesApiResponse(employeeFilterRequest);
        return ResponseEntity.status(apiResponse.getStatus()).body(apiResponse);
    }







//    @PostMapping("report/filter")
//    public ResponseEntity<?> getFilteredEmployees(@RequestBody EmployeeFilterRequest filterRequest) {
//        // Extract filter parameters from the request
//
//        Integer departmentMasterId = filterRequest.getDepartmentMasterId();
//        Boolean status = filterRequest.getStatus();
//        Timestamp startDate = filterRequest.getStartDate();
//        Timestamp endDate = filterRequest.getEndDate();
//        String docType = filterRequest.getDocType();
//
//        // Fetch filtered employees based on the filter parameters
//        List<EmployeeResponse> employees = employeeService.getFilteredEmployees(
//                departmentMasterBranchId, departmentMasterId, status, startDate, endDate);
//
//        // Set dynamic values for branch and department names (to be replaced with actual values)
//        String branchName = employees.isEmpty() ? "No Branch" : employees.get(0).getBranchName();
//        String departmentName = employees.isEmpty() ? "No department" : employees.get(0).getDepartmentName();
//
//        // Handle status as a string (active or inactive)
//        String statusString = (status != null) ? (status ? "active" : "inactive") : "";
//
//        // Format start and end dates
//        String formattedStartDate = (startDate != null) ? new SimpleDateFormat("dd/MM/yyyy").format(startDate) : "";
//        String formattedEndDate = (endDate != null) ? new SimpleDateFormat("dd/MM/yyyy").format(endDate) : "";
//        // Check if employees are found, if not, return a proper response
//        if (employees.isEmpty()) {
//            return ResponseEntity.noContent().build();
//        }
//
//        // Handle document type (PDF or EXCEL)
//        if ("PDF".equalsIgnoreCase(docType)) {
//            try {
//                // Generate PDF if requested
//                byte[] pdfData = pdfGenerator.generatePdf(employees, branchName, departmentName,
//                        statusString, formattedStartDate, formattedEndDate);
//                String dynamicFileName = pdfGenerator.getDynamicFileName(branchName, departmentName);
//                return ResponseEntity.ok()
//                        .header("Content-Type", "application/pdf")
//                        .header("Content-Disposition", "attachment; filename=" + dynamicFileName)
//                        .body(pdfData);
//            } catch (Exception e) {
//                // Handle exception (e.g., log it and return a server error response)
//                e.printStackTrace();
//                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
//                        .body("An error occurred while generating the PDF: " + e.getMessage());
//            }
//        } else if ("EXCEL".equalsIgnoreCase(docType)) {
//            // Generate Excel if requested
//            byte[] excelData = excelGenerator.generateExcel(employees);
//            return ResponseEntity.ok()
//                    .header("Content-Type", "application/vnd.ms-excel")
//                    .header("Content-Disposition", "attachment; filename=employees.xlsx")
//                    .body(excelData);
//        } else {
//            // If neither PDF nor Excel is requested, return the employee data as JSON
//            return ResponseEntity.ok(employees);
//        }
//    }


    // Endpoint to upload profile image
    @PostMapping("/upload/{employeeId}")
    public ResponseEntity<?> uploadProfileImage(
            @PathVariable Integer employeeId,
            @RequestParam("file") MultipartFile file) {
        try {
            // Find employee and save profile image
            Employee employee = employeeService.findById(employeeId);
            employeeService.saveProfileImage(employee, file);

            return ResponseEntity.ok("Image uploaded and saved successfully.");
        } catch (RuntimeException ex) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ex.getMessage());
        }
    }
    @GetMapping("/getImageSrc/{employeeId}")
    public ResponseEntity<?> getProfileImageSrc(@PathVariable Integer employeeId) {
        Employee employee = employeeService.findById(employeeId);

        ProfileImage profileImage = employeeService.findByEmployee(employee)
                .orElseThrow(() -> new ResourceNotFoundException("Profile image not found", "Employee ID", employeeId));

        String imagePath = profileImage.getDpImageSrc(); // e.g., D:/Dheeraj_Codes/Backend/Java/Projects/dms/Doc_Dp_Image/photo.JPG

        File imageFile = new File(imagePath);

        if (!imageFile.exists()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Image not found");
        }

        try {
            // Read the image as a byte array
            Path path = Paths.get(imagePath);
            byte[] imageBytes = Files.readAllBytes(path);

            // Return the image as a byte array with the correct MIME type
            return ResponseEntity.ok()
                    .contentType(MediaType.IMAGE_JPEG) // Assuming it's a JPEG; adjust based on actual image type
                    .body(imageBytes);
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error reading image");
        }
    }

    @PutMapping("/update/profile")
    public ResponseEntity<Employee> updateProfile(@RequestBody Employee employee) {
        try {
            // Get the logged-in employee's ID
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            Object principal = authentication.getPrincipal();
            Integer loggedInEmployeeId = null;

            if (principal instanceof UserDetails) {
                UserDetails userDetails = (UserDetails) principal;
                String email = userDetails.getUsername();
                Employee loggedInEmployee = employeeService.findByEmail(email);
                loggedInEmployeeId = loggedInEmployee.getId();
            }
            Employee updatedEmployee = employeeService.updateProfile(employee, loggedInEmployeeId);

            return new ResponseEntity<>(updatedEmployee, HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PutMapping("/{employeeId}/role/switch")
    public ResponseEntity<com.dmsBackend.response.ApiResponse<Employee>> switchEmployeeRole(
            @PathVariable String employeeId,
            @RequestBody RoleSwitchRequest roleSwitchRequest) {

        try {
            // Retrieve current authenticated user
            User currentUser = (User) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
            Employee currentEmployee = employeeService.findByEmail(currentUser.getUsername());

            // Call service method to switch role
            com.dmsBackend.response.ApiResponse<Employee> updatedEmployee = employeeService.switchEmployeeRole(
                    employeeId,
                    roleSwitchRequest.getTargetRoleName(),
                    currentEmployee
            );

            // Return success response
            return new ResponseEntity<>(updatedEmployee, HttpStatus.OK);

        } catch (IllegalStateException e) {
            // Handle the case when the target role is inactive
            com.dmsBackend.response.ApiResponse<Employee> errorResponse = new com.dmsBackend.response.ApiResponse<>();
            errorResponse.setMessage(e.getMessage());  // Set the message
            errorResponse.setStatus(HttpStatus.BAD_REQUEST.value());  // Set the status code

            // Return bad request response with the error message
            return new ResponseEntity<>(errorResponse, HttpStatus.BAD_REQUEST);

        } catch (ResourceNotFoundException e) {
            // Handle the case when the employee or role is not found
            com.dmsBackend.response.ApiResponse<Employee> errorResponse = new com.dmsBackend.response.ApiResponse<>();
            errorResponse.setMessage(e.getMessage());  // Set the message
            errorResponse.setStatus(HttpStatus.NOT_FOUND.value());  // Set the status code

            // Return not found response with the error message
            return new ResponseEntity<>(errorResponse, HttpStatus.NOT_FOUND);

        } catch (Exception e) {
            // Handle generic errors
            com.dmsBackend.response.ApiResponse<Employee> errorResponse = new com.dmsBackend.response.ApiResponse<>();
            errorResponse.setMessage("An unexpected error occurred.");
            errorResponse.setStatus(HttpStatus.INTERNAL_SERVER_ERROR.value());

            // Return internal server error response
            return new ResponseEntity<>(errorResponse, HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

}
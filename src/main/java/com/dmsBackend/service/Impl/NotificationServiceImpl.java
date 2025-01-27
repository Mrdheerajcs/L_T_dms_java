package com.dmsBackend.service.Impl;

import com.dmsBackend.entity.*;
import com.dmsBackend.payloads.Helper;
import com.dmsBackend.repository.DepartmentMasterRepository;
import com.dmsBackend.repository.EmployeeRepository;
import com.dmsBackend.repository.NotificationRepository;
import com.dmsBackend.response.NotificationDTO;
import com.dmsBackend.service.DepartmentMasterService;
import com.dmsBackend.service.EmployeeService;
import com.dmsBackend.service.NotificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Slf4j

public class NotificationServiceImpl implements NotificationService {

    @Autowired
    private NotificationRepository notificationRepository;

    @Lazy
    @Autowired
    private EmployeeService employeeService;

    @Autowired
    private DepartmentMasterService departmentMasterService;


    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    public void NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }
    // Create notification for document status change

    public void createDocumentNotification(DocumentHeader document) {
        String title;
        String message;
        String detailedMessage;

        if (document.getApprovalStatus() == DocApprovalStatus.APPROVED) {
            title = "Document Approved";
            message = "Your document " + document.getFileNo() + " has been approved";
            detailedMessage = String.format("""
            <!DOCTYPE html>
            <html>
            <head>
                <style>
                    .notification-card {
                        font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
                        max-width: 600px;
                        margin: 20px auto;
                        background: white;
                        border-radius: 12px;
                        box-shadow: 0 4px 6px rgba(0, 0, 0, 0.1);
                        overflow: hidden;
                    }
                    .header {
                        background: #4CAF50;
                        color: white;
                        padding: 20px;
                        text-align: center;
                        font-size: 1.25rem;
                        font-weight: 600;
                    }
                    .content {
                        padding: 20px;
                    }
                    .section {
                        margin-bottom: 20px;
                    }
                    .section-title {
                        font-size: 1.1rem;
                        font-weight: 600;
                        color: #333;
                        margin-bottom: 15px;
                        padding-bottom: 8px;
                        border-bottom: 2px solid #eee;
                    }
                    .info-row {
                        display: flex;
                        margin-bottom: 12px;
                        align-items: flex-start;
                    }
                    .label {
                        flex: 0 0 120px;
                        color: #666;
                        font-weight: 500;
                    }
                    .value {
                        flex: 1;
                        color: #333;
                        font-weight: 500;
                    }
                    .footer {
                        background: #f8f9fa;
                        padding: 15px;
                        text-align: center;
                        color: #666;
                        font-style: italic;
                    }
                    .emoji {
                        margin-right: 8px;
                    }
                </style>
            </head>
            <body>
                <div class="notification-card">
                    <div class="header">
                        <span class="emoji">📄</span> Document Approved
                    </div>
                    
                    <div class="content">
                        <div class="section">
                            <div class="section-title">
                                Document Details
                            </div>
                            <div class="info-row">
                                <div class="label">
                                    <span class="emoji">📎</span> Title
                                </div>
                                <div class="value">%s</div>
                            </div>
                            <div class="info-row">
                                <div class="label">
                                    <span class="emoji">📋</span> File No
                                </div>
                                <div class="value">%s</div>
                            </div>
                            <div class="info-row">
                                <div class="label">
                                    <span class="emoji">📌</span> Subject
                                </div>
                                <div class="value">%s</div>
                            </div>
                        </div>

                        <div class="section">
                            <div class="section-title">
                                <span class="emoji">✅</span> Approval Information
                            </div>
                            <div class="info-row">
                                <div class="label">
                                    <span class="emoji">👤</span> ApprovedBy
                                </div>
                                <div class="value">%s</div>
                            </div>
                            <div class="info-row">
                                <div class="label">
                                    <span class="emoji">🕒</span> ApprovedOn
                                </div>
                                <div class="value">%s</div>
                            </div>
                        </div>
                    </div>

                    <div class="footer">
                        <span class="emoji">✨</span> Thank you for your submission!
                    </div>
                </div>
            </body>
            </html>
            """,
                    document.getTitle(),
                    document.getFileNo(),
                    document.getSubject(),
                    document.getEmployeeBy().getName(),
                    document.getApprovalStatusOn()
            );
        } else if (document.getApprovalStatus() == DocApprovalStatus.REJECTED) {
            title = "Document Rejected";
            message = "Your document " + document.getFileNo() + " has been rejected";
            detailedMessage = String.format("""
            <!DOCTYPE html>
            <html>
            <head>
                <style>
                    .notification-card {
                        font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
                        max-width: 600px;
                        margin: 20px auto;
                        background: white;
                        border-radius: 12px;
                        box-shadow: 0 4px 6px rgba(0, 0, 0, 0.1);
                        overflow: hidden;
                    }
                    .header {
                        background: #f44336;
                        color: white;
                        padding: 20px;
                        text-align: center;
                        font-size: 1.25rem;
                        font-weight: 600;
                    }
                    .content {
                        padding: 20px;
                    }
                    .section {
                        margin-bottom: 20px;
                    }
                    .section-title {
                        font-size: 1.1rem;
                        font-weight: 600;
                        color: #333;
                        margin-bottom: 15px;
                        padding-bottom: 8px;
                        border-bottom: 2px solid #eee;
                    }
                    .info-row {
                        display: flex;
                        margin-bottom: 12px;
                        align-items: flex-start;
                    }
                    .label {
                        flex: 0 0 120px;
                        color: #666;
                        font-weight: 500;
                    }
                    .value {
                        flex: 1;
                        color: #333;
                        font-weight: 500;
                    }
                    .footer {
                        background: #f8f9fa;
                        padding: 15px;
                        text-align: center;
                        color: #666;
                        font-style: italic;
                    }
                    .emoji {
                        margin-right: 8px;
                    }
                </style>
            </head>
            <body>
                <div class="notification-card">
                    <div class="header">
                        <span class="emoji">📄</span> Document Rejected
                    </div>
                    
                    <div class="content">
                        <div class="section">
                            <div class="section-title">
                                Document Details
                            </div>
                            <div class="info-row">
                                <div class="label">
                                    <span class="emoji">📎</span> Title
                                </div>
                                <div class="value">%s</div>
                            </div>
                            <div class="info-row">
                                <div class="label">
                                    <span class="emoji">📋</span> File No
                                </div>
                                <div class="value">%s</div>
                            </div>
                            <div class="info-row">
                                <div class="label">
                                    <span class="emoji">📌</span> Subject
                                </div>
                                <div class="value">%s</div>
                            </div>
                        </div>

                        <div class="section">
                            <div class="section-title">
                                <span class="emoji">❌</span> Rejection Information
                            </div>
                            <div class="info-row">
                                <div class="label">
                                    <span class="emoji">👤</span> RejectedBy
                                </div>
                                <div class="value">%s</div>
                            </div>
                            <div class="info-row">
                                <div class="label">
                                    <span class="emoji">❗</span> Reason
                                </div>
                                <div class="value">%s</div>
                            </div>
                            <div class="info-row">
                                <div class="label">
                                    <span class="emoji">🕒</span> RejectedOn
                                </div>
                                <div class="value">%s</div>
                            </div>
                        </div>
                    </div>

                    <div class="footer">
                        <span class="emoji">📝</span> Please review and resubmit if needed.
                    </div>
                </div>
            </body>
            </html>
            """,
                    document.getTitle(),
                    document.getFileNo(),
                    document.getSubject(),
                    document.getEmployeeBy().getName(),
                    document.getRejectionReason(),
                    document.getApprovalStatusOn()
            );
        } else {
            return; // Don't create notification for other statuses
        }

        Notification notification = Notification.builder()
                .employee(document.getEmployee())
                .title(title)
                .message(message)
                .detailedMessage(detailedMessage)
                .type(document.getApprovalStatus() == DocApprovalStatus.APPROVED ?
                        NotificationType.DOCUMENT_APPROVAL : NotificationType.DOCUMENT_REJECTION)
                .isRead(false)
                .referenceId(document.getId())
                .referenceType("DOCUMENT")
                .build();
        notificationRepository.save(notification);
    }
    // Create notification for employee updates
    public void createEmployeeUpdateNotification(Employee employee, String updateType, Map<String, Boolean> changedFields) {
        String title;
        String message;
        String detailedMessage;

        // Ensure changedFields is not null
        if (changedFields == null) {
            changedFields = new HashMap<>();
        }


        if ("STATUS_CHANGE".equals(updateType)) {
            // Status change notification code remains unchanged
            title = "Account Status Updated";
            message = "Your account status has been " + (employee.isActive() ? "activated" : "deactivated");
            String statusColor = employee.isActive() ? "#28a745" : "#dc3545";

            detailedMessage = String.format("""
            <!DOCTYPE html>
            <html lang='en'>
            <head>
            <style>
                body { font-family: Arial, sans-serif; line-height: 1.6; color: #333; }
                table { width: 100%%; border-collapse: collapse; }
                th, td { padding: 10px; border-bottom: 1px solid #ddd; }
                th { background-color: #f2f2f2; }
            </style>
            </head>
            <body>
            <h2>Employee Status Update</h2>
            <p>Your employee status has been updated to: 
               <span style='font-weight: bold; color: %s;'>%s</span></p>
            <h3>Updated Details:</h3>
            <table>
                <tr><th>Name</th><td>%s</td></tr>
                <tr><th>Email</th><td>%s</td></tr>
                <tr><th>Mobile</th><td>%s</td></tr>
                <tr><th>Branch</th><td>%s</td></tr>
                <tr><th>Department</th><td>%s</td></tr>
            </table>
            <p><strong>If you did not request this change, please contact the administrator immediately.</strong></p>
                            "<div class='footer'>"
                                                 "<p>Best regards,<br>The Company Team</p>"
                                                "</div>"
                                                 "</div>"
            </body>
            </html>
            """,
                    statusColor,
                    employee.isActive() ? "Activated" : "Deactivated",
                    employee.getName(),
                    employee.getEmail(),
                    employee.getMobile(),
                    employee.getBranch() != null ? employee.getBranch().getName() : "N/A",
                    employee.getDepartment() != null ? employee.getDepartment().getName() : "N/A"
            );
        } else {
            title = "Profile Updated";
            message = "Your profile information has been updated";

            // Safely check if fields were changed using getOrDefault
            detailedMessage = String.format("""
            <!DOCTYPE html>
            <html lang='en'>
            <head>
            <style>
                body { font-family: Arial, sans-serif; line-height: 1.6; color: #333; }
                table { width: 100%%; border-collapse: collapse; }
                th, td { padding: 10px; border-bottom: 1px solid #ddd; }
                th { background-color: #f2f2f2; }
                .highlight { background-color: #fffacd; font-weight: bold; }
            </style>
            </head>
            <body>
            <h2>Profile Update Details</h2>
            <table>
                <tr><th>Field</th><th>Value</th></tr>
                <tr%s><td>Name</td><td>%s</td></tr>
                <tr%s><td>Email</td><td>%s</td></tr>
                <tr%s><td>Mobile</td><td>%s</td></tr>
                <tr%s><td>Branch</td><td>%s</td></tr>
                <tr%s><td>Department</td><td>%s</td></tr>
            </table>
            <p><strong>If you did not request this change, please contact the administrator immediately.</strong></p>
             "<div class='footer'>"
                                                 "<p>Best regards,<br>The Company Team</p>"
                                                "</div>"
                                                 "</div>"
            </body>
            </html>
            """,
                    changedFields.getOrDefault("name", false) ? " class='highlight'" : "",
                    employee.getName(),
                    changedFields.getOrDefault("email", false) ? " class='highlight'" : "",
                    employee.getEmail(),
                    changedFields.getOrDefault("mobile", false) ? " class='highlight'" : "",
                    employee.getMobile(),
                    changedFields.getOrDefault("branch", false) ? " class='highlight'" : "",
                    employee.getBranch() != null ? employee.getBranch().getName() : "N/A",
                    changedFields.getOrDefault("department", false) ? " class='highlight'" : "",
                    employee.getDepartment() != null ? employee.getDepartment().getName() : "N/A"
            );
        }

        Notification notification = Notification.builder()
                .employee(employee)
                .title(title)
                .message(message)
                .detailedMessage(detailedMessage)
                .type("STATUS_CHANGE".equals(updateType) ?
                        NotificationType.EMPLOYEE_STATUS_CHANGE : NotificationType.EMPLOYEE_UPDATE)
                .isRead(false)
                .referenceId(employee.getId())
                .referenceType("EMPLOYEE")
                .build();

        notificationRepository.save(notification);
    }

    // Add this method to NotificationServiceImpl class
    public void createRoleAssignmentNotification(Employee employee, RoleMaster newRole, Employee assignedBy) {
        String title = "Role Assignment";
        String message = "You have been assigned a new role: " + newRole.getRole();


        String detailedMessage = String.format("""
        <!DOCTYPE html>
        <html lang='en'>
        <head>
        <style>
            body { font-family: Arial, sans-serif; line-height: 1.6; color: #333; }
            table { width: 100%%; border-collapse: collapse; }
            th, td { padding: 10px; border-bottom: 1px solid #ddd; }
            th { background-color: #f2f2f2; }
            .highlight { color: #2196F3; font-weight: bold; }
        </style>
        </head>
        <body>
        <h2>Role Assignment Notification</h2>
        <table>
            <tr>
                <th>Employee Name</th>
                <td>%s</td>
            </tr>
            <tr>
                <th>New Role</th>
                <td class='highlight'>%s</td>
            </tr>
            <tr>
                <th>Assigned By</th>
                <td>%s</td>
            </tr>
            <tr>
                <th>Assignment Date</th>
                <td>%s</td>
            </tr>
            <tr>
                <th>Branch</th>
                <td>%s</td>
            </tr>
            <tr>
                <th>Department</th>
                <td>%s</td>
            </tr>
        </table>
        <p><strong>Note:</strong> This role change grants you new permissions and responsibilities in the system.</p>
        <p><strong>If you believe this role assignment was made in error, please contact the administrator immediately.</strong></p>
        <div class='footer'>
            <p>Best regards,<br>The Company Team</p>
        </div>
        </body>
        </html>
        """,
                employee.getName(),
                newRole.getRole(),
                assignedBy.getName(),
                Helper.getCurrentTimeStamp(),
                employee.getBranch() != null ? employee.getBranch().getName() : "N/A",
                employee.getDepartment() != null ? employee.getDepartment().getName() : "N/A"
        );

        Notification notification = Notification.builder()

                .employee(employee)
                .title(title)
                .message(message)
                .detailedMessage(detailedMessage)
                .type(NotificationType.ROLE_UPDATE)
                .isRead(false)
                .referenceId(employee.getId())
                .referenceType("EMPLOYEE")
                .build();
        System.out.println("Notification type being saved: " + notification.getType());

        notificationRepository.save(notification);
    }

    public void createNewEmployeeNotification(Employee newEmployee) {

        DepartmentMaster department = newEmployee.getDepartment();
        if (department == null || department.getName() == null) {
            department = departmentMasterService.findById(newEmployee.getDepartment().getId());
            newEmployee.setDepartment(department); // Update the department in newEmployee for future use
        }

        // Find all employees with DEPARTMENT_ADMIN role in the same department
        List<Employee> departmentAdmins = employeeService.findByDepartmentAndRole(
                newEmployee.getDepartment().getId(),
                "DEPARTMENT ADMIN"
        );

        String title = "New Employee Added";
        String message = String.format(
                "%s is added in your %s. Please assign a role.",
                newEmployee.getName(),
                newEmployee.getDepartment().getName()
        );
        String detailedMessage = String.format("""
        <!DOCTYPE html>
        <html lang='en'>
        <head>
        <style>
            body { font-family: Arial, sans-serif; line-height: 1.6; color: #333; }
            table { width: 100%%; border-collapse: collapse; }
            th, td { padding: 10px; border-bottom: 1px solid #ddd; }
            th { background-color: #f2f2f2; }
            .highlight { color: #2196F3; font-weight: bold; }
        </style>
        </head>
        <body>
        <h2>New Employee Notification</h2>
        <table>
            <tr>
                <th>Employee Name</th>
                <td class='highlight'>%s</td>
            </tr>
            <tr>
                <th>Employee ID</th>
                <td>%s</td>
            </tr>
            <tr>
                <th>Email</th>
                <td>%s</td>
            </tr>
            <tr>
                <th>Department</th>
                <td>%s</td>
            </tr>
            <tr>
                <th>Branch</th>
                <td>%s</td>
            </tr>
            <tr>
                <th>Joined Date</th>
                <td>%s</td>
            </tr>
        </table>
        <p><strong>Note:</strong> Please ensure to welcome the new employee and provide necessary assistance.</p>
        <div class='footer'>
            <p>Best regards,<br>The HR Team</p>
        </div>
        </body>
        </html>
        """,
                newEmployee.getName(),
                newEmployee.getId(),
                newEmployee.getEmail(),
                department.getName(),
                newEmployee.getBranch().getName(),
                newEmployee.getCreatedOn().toString()
        );

        for (Employee admin : departmentAdmins) {
            Notification notification = Notification.builder()
                    .employee(admin)
                    .title(title)
                    .message(message)
                    .detailedMessage(detailedMessage)
                    .type(NotificationType.NEW_EMPLOYEE_ADDED)
                    .isRead(false)
                    .referenceId(newEmployee.getId())
                    .referenceType("EMPLOYEE")
                    .createdOn(new Timestamp(System.currentTimeMillis()))
                    .build();

            notificationRepository.save(notification);
        }
    }

    @Override
    public void createNewDocumentSavedNotification(DocumentHeader document) {
        try {
            log.info("Starting notification creation for document ID: {}", document.getId());

            // Fetch full employee details
            Employee creator = document.getEmployee();
            if (creator == null) {
                log.error("Document creator not found for document ID: {}", document.getId());
                return;
            }
            log.info("Document creator: {} (ID: {})", creator.getName(), creator.getId());

            // Get department
            DepartmentMaster department = creator.getDepartment();
            if (department == null) {
                log.error("Department not found for employee ID: {}", creator.getId());
                return;
            }
            log.info("Department: {} (ID: {})", department.getName(), department.getId());

            // Find department admins
            log.info("Searching for DEPARTMENT_ADMIN in department ID: {}", department.getId());
            List<Employee> departmentAdmins = employeeRepository.findByDepartmentIdAndRoleRole(
                    department.getId(),
                    "DEPARTMENT ADMIN"
            );

            log.info("Found {} department admins", departmentAdmins.size());

            if (departmentAdmins.isEmpty()) {
                log.warn("No department admins found - notification creation stopped");
                return;
            }

            // Create notifications
            for (Employee admin : departmentAdmins) {
                try {
                    log.info("Creating notification for admin: {}", admin.getName());

                    Notification notification = Notification.builder()
                            .employee(admin)
                            .title("New Document Added")
                            .message("New document '" + document.getTitle() + "' added in " + department.getName())
                            .detailedMessage(createDetailedMessage(document, admin))
                            .type(NotificationType.NEW_DOCUMENT)
                            .isRead(false)
                            .referenceId(document.getId())
                            .referenceType("DOCUMENT")
                            .createdOn(new Timestamp(System.currentTimeMillis()))
                            .build();

                    Notification savedNotification = notificationRepository.save(notification);
                    log.info("Successfully created notification ID: {} for admin: {}", savedNotification.getId(), admin.getName());
                } catch (Exception e) {
                    log.error("Error creating notification for admin {}: {}", admin.getName(), e.getMessage(), e);
                }
            }

            log.info("Completed notification creation for document ID: {}", document.getId());

        } catch (Exception e) {
            log.error("Error in notification creation for document ID {}: {}", document.getId(), e.getMessage(), e);
        }
    }

    private String createDetailedMessage(DocumentHeader document, Employee admin) {
        StringBuilder message = new StringBuilder();
        message.append("<!DOCTYPE html>")
                .append("<html lang='en'>")
                .append("<head>")
                .append("<style>")
                .append("body { font-family: Arial, sans-serif; margin: 20px; line-height: 1.6; color: #333; }")
                .append("h2 { color: #4CAF50; text-align: center; }")
                .append("table { width: 100%; border-collapse: collapse; margin-top: 20px; }")
                .append("th, td { text-align: left; padding: 12px; border-bottom: 1px solid #ddd; }")
                .append("th { background-color: #f2f2f2; color: #333; font-weight: bold; }")
                .append("td { color: #555; }")
                .append("p { margin-top: 20px; font-size: 14px; }")
                .append(".action { font-weight: bold; color: #FF5722; }")
                .append("</style>")
                .append("</head>")
                .append("<body>")
                .append("<h2>New Document Added</h2>")
                .append("<table>")
                .append("<tr><th>Title</th><td>").append(document.getTitle()).append("</td></tr>")
                .append("<tr><th>File No</th><td>").append(document.getFileNo()).append("</td></tr>")
                .append("<tr><th>Subject</th><td>").append(document.getSubject()).append("</td></tr>");

        if (document.getEmployee() != null) {
            message.append("<tr><th>Created By</th><td>").append(document.getEmployee().getName()).append("</td></tr>");
        }

        if (admin.getDepartment() != null) {
            message.append("<tr><th>Department</th><td>").append(admin.getDepartment().getName()).append("</td></tr>");
        } else {
            message.append("<tr><th>Department</th><td>Not specified</td></tr>");
        }

        message.append("<tr><th>Created On</th><td>")
                .append(new java.text.SimpleDateFormat("dd MMM yyyy HH:mm:ss").format(document.getCreatedOn()))
                .append("</td></tr>")
                .append("</table>")
                .append("<p><span class='action'>Action Required:</span> Please review this document at your earliest convenience.</p>")
                .append("</body>")
                .append("</html>");

        return message.toString();
    }


    public void createCustomNotification(Employee employee, String title, String message, String detailedMessage, NotificationType type, Integer referenceId, String referenceType) {
        Notification notification = Notification.builder()
                .employee(employee)
                .title(title)
                .message(message)
                .detailedMessage(detailedMessage)
                .type(type)
                .isRead(false)
                .referenceId(referenceId)
                .referenceType(referenceType)
                .build();

        notificationRepository.save(notification);
    }

    // Get user's notifications
    public List<NotificationDTO> getUserNotifications(Integer employeeId) {
        return notificationRepository.findByEmployeeIdOrderByCreatedOnDesc(employeeId)
                .stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    public void markAsRead(Long notificationId) {
        try {
            notificationRepository.findById(notificationId).ifPresent(notification -> {
                notification.setRead(true);
                notification.setReadOn(new Timestamp(System.currentTimeMillis())); // Add timestamp when notification is read
                notificationRepository.save(notification);
                log.info("Notification {} marked as read", notificationId);
            });
        } catch (Exception e) {
            log.error("Error marking notification {} as read: {}", notificationId, e.getMessage(), e);
            throw e;
        }
    }

    // Get unread count
    public Map<String, Long> getUnreadCount(Integer employeeId, String role) {
        Map<String, Long> counts = new HashMap<>();

        if ("USER".equals(role)) {
            long userNotificationCount = notificationRepository.countByEmployee_IdAndTypeInAndIsReadFalse(
                    employeeId,
                    Arrays.asList(
                            NotificationType.EMPLOYEE_UPDATE,
                            NotificationType.EMPLOYEE_STATUS_CHANGE,
                            NotificationType.ROLE_UPDATE,
                            NotificationType.DOCUMENT_APPROVAL,
                            NotificationType.DOCUMENT_REJECTION
                    )
            );
            counts.put("unreadCount", userNotificationCount);
        } else if ("DEPARTMENT ADMIN".equals(role)) {
            // Count notifications for NEW_DOCUMENT
            long newDocumentCount = notificationRepository.countByEmployee_IdAndTypeAndIsReadFalse(
                    employeeId,
                    NotificationType.NEW_DOCUMENT
            );

            // Count notifications for NEW_EMPLOYEE_ADDED
            long newEmployeeCount = notificationRepository.countByEmployee_IdAndTypeAndIsReadFalse(
                    employeeId,
                    NotificationType.NEW_EMPLOYEE_ADDED
            );

            // Sum up the total unread count
            long totalCount = newEmployeeCount + newDocumentCount;
            counts.put("unreadCount", totalCount);
        }

        return counts;
    }

    private NotificationDTO convertToDTO(Notification notification) {
        return NotificationDTO.builder()
                .id(notification.getId())
                .title(notification.getTitle())
                .message(notification.getMessage())
                .detailedMessage(notification.getDetailedMessage())
                .type(notification.getType())
                .isRead(notification.isRead())
                .createdOn(notification.getCreatedOn())
                .referenceId(notification.getReferenceId())
                .referenceType(notification.getReferenceType())
                .build();
    }

}

package com.dmsBackend.security;

import com.dmsBackend.entity.ApiAccessByRole;
import com.dmsBackend.entity.Employee;
import com.dmsBackend.repository.ApiAccessByRoleRepository;
import com.dmsBackend.repository.EmployeeRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

@Component
public class RoleApiAuthorizationFilter extends OncePerRequestFilter {

    private final ApiAccessByRoleRepository apiAccessRepo;
    private final EmployeeRepository employeeRepository;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    public RoleApiAuthorizationFilter(
            ApiAccessByRoleRepository apiAccessRepo,
            EmployeeRepository employeeRepository
    ) {
        this.apiAccessRepo = apiAccessRepo;
        this.employeeRepository = employeeRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        // Allow preflight
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String requestPath = request.getRequestURI();
        String method = request.getMethod();

        // Public APIs
        if (isPublicApi(requestPath)) {
            filterChain.doFilter(request, response);
            return;
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            filterChain.doFilter(request, response);
            return;
        }

        String email = ((User) auth.getPrincipal()).getUsername();
        Employee employee = employeeRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Employee not found"));

        Integer roleId = employee.getRole().getId();

        List<ApiAccessByRole> rules =
                apiAccessRepo.findByRoleAndMethodFlexible(roleId, method);

        String action = request.getParameter("action"); // view / download
        String status = request.getParameter("status"); // APPROVED / REJECTED
        String isDeleted = request.getParameter("isDeleted"); // true / false


        Optional<ApiAccessByRole> matchedRule = rules.stream()
                .filter(rule -> {

                    String apiPattern = rule.getApi().getEndpoint();
                    String working = rule.getApi().getWorking();

                    /* =========================
                       VIEW DOCUMENTS
                       ========================= */
                    if (pathMatcher.match("/api/documents/view/**", requestPath)) {
                        return apiPattern.equals("/api/documents/view/**");
                    }

                    /* =========================
                       DOWNLOAD / VIEW (same controller)
                       ========================= */
                    if (pathMatcher.match("/api/documents/download/**", requestPath)) {

                        if ("view".equalsIgnoreCase(action)) {
                            return apiPattern.equals("/api/documents/view/**");
                        }

                        return apiPattern.equals("/api/documents/download/**");
                    }

                    /* =========================
                       APPROVE / REJECT DOCUMENT
                       ========================= */
                    if (pathMatcher.match("/api/documents/**/approval-status", requestPath)) {

                        if ("APPROVED".equalsIgnoreCase(status)) {
                            return apiPattern.equals("/api/documents/**/approval-status")
                                    && "Approve Document".equalsIgnoreCase(working);
                        }

                        if ("REJECTED".equalsIgnoreCase(status)) {
                            return apiPattern.equals("/api/documents/**/approval-status")
                                    && "Reject Document".equalsIgnoreCase(working);
                        }

                        // status missing or invalid → deny by default
                        return false;
                    }

                    /* =========================
                      TRASH / UNTRASH
                       ========================= */

                    if (pathMatcher.match("/api/documents/delete-status/**", requestPath)) {

                        if ("true".equalsIgnoreCase(isDeleted)) {
                            return apiPattern.equals("/api/documents/delete-status/**")
                                    && "Trash Document".equalsIgnoreCase(working);
                        }

                        if ("false".equalsIgnoreCase(isDeleted)) {
                            return apiPattern.equals("/api/documents/delete-status/**")
                                    && "Untrash Document".equalsIgnoreCase(working);
                        }

                        return false; // safety
                    }


                    if(apiPattern.contains("/api/EmpRole/")) {

                        String[] endpoints = apiPattern.split(",");
                        for(String ep : endpoints) {
                            ep = ep.trim();

                            // Debug: print the path we are checking
                            System.out.println("[DEBUG] Checking EmpRole endpoint: " + ep + " against request: " + requestPath);

                            // exact path match
                            if(pathMatcher.match(ep, requestPath)) {

                                // HTTP method match
                                String[] allowedMethods = rule.getApi().getMethod().split(",");
                                for(String m : allowedMethods) {
                                    if(m.trim().equalsIgnoreCase(request.getMethod())) {
                                        System.out.println("[DEBUG] MATCHED: " + requestPath + " with method " + request.getMethod() + " → will be blocked if status=true");
                                        return true; // matched → block
                                    }
                                }

                                System.out.println("[DEBUG] Endpoint matched but method did NOT match: " + request.getMethod());
                            }
                        }

                        // No match found for this rule
                        System.out.println("[DEBUG] No EmpRole match for: " + requestPath);
                        return false; // other EmpRole APIs unaffected
                    }




                    /* =========================
                       DEFAULT MATCH
                       ========================= */
                    return pathMatcher.match(apiPattern, requestPath);
                })
                // most specific endpoint wins
                .sorted((a, b) ->
                        b.getApi().getEndpoint().length()
                                - a.getApi().getEndpoint().length()
                )
                .findFirst();

        // If rule exists AND status = true → BLOCK
        if (matchedRule.isPresent()
                && Boolean.TRUE.equals(matchedRule.get().getStatus())) {

            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json");
            response.getWriter().write("""
                {
                  "message": "You are not authorized to access this resource"
                }
            """);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean isPublicApi(String path) {
        return path.startsWith("/auth")
                || path.startsWith("/swagger")
                || path.startsWith("/v3/api-docs")
                || path.equals("/error");
    }
}

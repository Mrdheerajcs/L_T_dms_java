package com.dmsBackend.license.filter;

import com.dmsBackend.license.entity.LicenseStatus;
import com.dmsBackend.license.service.LicenseService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Runs after JWT validation.
 * - If NOT_ACTIVATED  → block ALL /api/** requests (except /license/**)
 * - If EXPIRED/REVOKED → allow GET only (read-only), block POST/PUT/PATCH/DELETE
 * - If ACTIVE/GRACE   → allow everything
 */
@Component
public class LicenseFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(LicenseFilter.class);

    private final LicenseService licenseService;

    public LicenseFilter(LicenseService licenseService) {
        this.licenseService = licenseService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();

        // Always allow preflight
        if ("OPTIONS".equalsIgnoreCase(method)) return true;

        // Always allow license management + auth + swagger + error
        if (path.startsWith("/license")
                || path.startsWith("/auth")
                || path.startsWith("/languageMaster")
                || path.startsWith("/swagger")
                || path.startsWith("/v3/api-docs")
                || path.startsWith("/webjars")
                || path.equals("/error")
                || path.equals("/")) {
            return true;
        }
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        LicenseService.CachedLicense c = licenseService.getCached();

        // ── 1. NO LICENSE → block everything except license endpoints ──
        if (c.status == LicenseStatus.NOT_ACTIVATED) {
            log.warn("Blocked: no active license | path={}", request.getRequestURI());
            deny(response, "DMS_LICENSE_NOT_ACTIVATED",
                    "No license activated. Please activate a license to continue.");
            return;
        }

        // ── 2. INVALID → block everything (tampering) ──
        if (c.status == LicenseStatus.INVALID) {
            log.error("Blocked: license payload tampered | path={}", request.getRequestURI());
            deny(response, "DMS_LICENSE_INVALID",
                    "License integrity check failed. Contact support.");
            return;
        }

        // ── 3. EXPIRED or REVOKED → read-only mode ──
        if (c.status == LicenseStatus.EXPIRED || c.status == LicenseStatus.REVOKED) {
            String method = request.getMethod();
            boolean isMutation = !"GET".equalsIgnoreCase(method)
                    && !"HEAD".equalsIgnoreCase(method)
                    && !"OPTIONS".equalsIgnoreCase(method);

            if (isMutation) {
                log.warn("Blocked write: license {} | path={} method={}",
                        c.status, request.getRequestURI(), method);
                deny(response, "DMS_LICENSE_EXPIRED",
                        "License expired or revoked. System is in read-only mode. Please contact support.");
                return;
            }
            log.info("Read-only access allowed: path={}", request.getRequestURI());
        }

        filterChain.doFilter(request, response);
    }

    private void deny(HttpServletResponse response, String code, String message) throws IOException {
        response.setStatus(403);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(String.format(
                "{\"error\":\"%s\",\"message\":\"%s\",\"licenseBlocked\":true}",
                code, message
        ));
    }
}
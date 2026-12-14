package com.scwms.common.audit;

import com.scwms.common.Roles;
import com.scwms.common.web.PageResponse;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin-only endpoint exposing each microservice's audit trail.
 */
@RestController
@RequestMapping("/api/audit")
@ConditionalOnBean(EntityManagerFactory.class)
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping
    @PreAuthorize("hasRole('" + Roles.ADMIN + "')")
    public PageResponse<AuditEntry> listAuditLogs(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String actor,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size
    ) {
        int boundedSize = Math.min(Math.max(size, 1), 100);
        return auditService.search(entityType, actor, PageRequest.of(Math.max(page, 0), boundedSize));
    }
}
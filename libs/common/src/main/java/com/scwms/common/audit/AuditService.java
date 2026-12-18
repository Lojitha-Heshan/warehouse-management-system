package com.scwms.common.audit;

import com.scwms.common.CurrentUser;
import com.scwms.common.web.CorrelationIdFilter;
import com.scwms.common.web.PageResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Persists and queries audit entries using the owning microservice's EntityManager.
 */
@Service
@ConditionalOnProperty(prefix = "spring.datasource", name = "url")
public class AuditService {

    @PersistenceContext
    private EntityManager entityManager;

    @Transactional
    public void log(String action, String entityType, String entityId, String outcome, String details) {
        persistEntry(action, entityType, entityId, outcome, details);
    }

    /**
     * Persists an audit entry in an independent transaction so failure/compensation
     * records survive even when the caller's transaction rolls back.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logInNewTransaction(String action, String entityType, String entityId, String outcome, String details) {
        persistEntry(action, entityType, entityId, outcome, details);
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditEntry> search(String entityType, String actor, Pageable pageable) {
        String normalizedEntityType = normalize(entityType);
        String normalizedActor = normalize(actor);

        TypedQuery<AuditEntry> query = entityManager.createQuery(
                """
                SELECT a FROM AuditEntry a
                WHERE (:entityType IS NULL OR a.entityType = :entityType)
                  AND (:actor IS NULL OR a.actor = :actor)
                ORDER BY a.occurredAt DESC
                """,
                AuditEntry.class
        );
        query.setParameter("entityType", normalizedEntityType);
        query.setParameter("actor", normalizedActor);
        query.setFirstResult((int) pageable.getOffset());
        query.setMaxResults(pageable.getPageSize());

        TypedQuery<Long> countQuery = entityManager.createQuery(
                """
                SELECT COUNT(a) FROM AuditEntry a
                WHERE (:entityType IS NULL OR a.entityType = :entityType)
                  AND (:actor IS NULL OR a.actor = :actor)
                """,
                Long.class
        );
        countQuery.setParameter("entityType", normalizedEntityType);
        countQuery.setParameter("actor", normalizedActor);

        List<AuditEntry> items = query.getResultList();
        long total = countQuery.getSingleResult();
        return PageResponse.from(new PageImpl<>(items, pageable, total));
    }

    private void persistEntry(String action, String entityType, String entityId, String outcome, String details) {
        CurrentUser user = CurrentUser.get().orElse(null);
        String actor = user != null ? user.username() : "system";
        String actorId = user != null ? user.userId() : null;
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);

        AuditEntry entry = new AuditEntry(
                actor,
                actorId,
                action,
                entityType,
                entityId,
                outcome,
                details,
                correlationId
        );
        entityManager.persist(entry);
    }

    private String normalize(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
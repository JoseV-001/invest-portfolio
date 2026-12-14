package com.invest.repository;

import com.invest.domain.model.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    Optional<AuditLog> findTopByUserIdAndActionOrderByCreatedAtDesc(Long userId, String action);

    @Query("""
            SELECT a FROM AuditLog a
            WHERE (:userId IS NULL OR a.userId = :userId)
              AND (:action IS NULL OR a.action = :action)
              AND (:q IS NULL OR LOWER(COALESCE(a.userEmail, '')) LIKE :q
                   OR LOWER(COALESCE(a.userName, '')) LIKE :q
                   OR LOWER(COALESCE(a.details, '')) LIKE :q
                   OR LOWER(COALESCE(a.ipAddress, '')) LIKE :q)
            ORDER BY a.createdAt DESC, a.id DESC
            """)
    Page<AuditLog> searchLogs(
            @Param("userId") Long userId,
            @Param("action") String action,
            @Param("q") String q,
            Pageable pageable);
}

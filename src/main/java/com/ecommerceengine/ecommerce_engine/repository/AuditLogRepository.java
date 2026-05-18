package com.ecommerceengine.ecommerce_engine.repository;

import com.ecommerceengine.ecommerce_engine.model.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    List<AuditLog> findByEventTypeOrderByCreatedAtDesc(String eventType);

    List<AuditLog> findByEntityTypeAndEntityIdOrderByCreatedAtDesc(String entityType, Long entityId);

    List<AuditLog> findTop50ByOrderByCreatedAtDesc();
}

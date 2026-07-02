package com.ecommerceengine.ecommerce_engine.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "audit_logs")
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
public class AuditLog extends BaseEntity {

    @Column(nullable = false)
    private String eventType; 

    @Column(nullable = false)
    private String entityType; 

    private Long entityId; 

    @Column(nullable = false)
    private String action; 

    @Lob
    @Column(columnDefinition = "TEXT")
    private String details; 

    private String performedBy; 

    private String ipAddress; 

    @Enumerated(EnumType.STRING)
    private LogStatus status;

    private String errorMessage; 

    public enum LogStatus {
        SUCCESS,
        FAILURE,
        PENDING
    }
}

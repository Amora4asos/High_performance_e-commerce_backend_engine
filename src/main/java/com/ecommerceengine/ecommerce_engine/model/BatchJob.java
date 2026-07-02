package com.ecommerceengine.ecommerce_engine.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "batch_jobs")
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
public class BatchJob extends BaseEntity {

    @Column(nullable = false, unique = true)
    private String jobName; 

    @Enumerated(EnumType.STRING)
    private JobStatus status;

    private Integer totalItems; 

    private Integer processedItems; 

    private Integer failedItems; 

    private Integer chunkSize; 

    private LocalDateTime startedAt;

    private LocalDateTime completedAt;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String resultSummary; 

    @Lob
    @Column(columnDefinition = "TEXT")
    private String errorDetails; 

    public enum JobStatus {
        PENDING,    
        RUNNING,    
        COMPLETED,  
        FAILED,     
        CANCELLED   
    }


    public int getProgressPercent() {
        if (totalItems == null || totalItems == 0) return 0;
        int processed = processedItems != null ? processedItems : 0;
        return (processed * 100) / totalItems;
    }
}

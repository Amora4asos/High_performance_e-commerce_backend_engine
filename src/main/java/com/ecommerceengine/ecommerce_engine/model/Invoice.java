package com.ecommerceengine.ecommerce_engine.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "invoices")
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
public class Invoice extends BaseEntity {

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false, unique = true)
    private Order order;

    @Column(nullable = false, unique = true)
    private String invoiceNumber; 

    @Column(nullable = false)
    private BigDecimal totalAmount;

    @Column(nullable = false)
    private BigDecimal taxAmount; 

    @Column(nullable = false)
    private BigDecimal finalAmount; 

    @Enumerated(EnumType.STRING)
    private InvoiceStatus status;

    private String paymentMethod; 

    private LocalDateTime issuedAt;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String invoiceContent; 

    public enum InvoiceStatus {
        PENDING,    
        GENERATED,  
        SENT,       
        FAILED      
    }
}

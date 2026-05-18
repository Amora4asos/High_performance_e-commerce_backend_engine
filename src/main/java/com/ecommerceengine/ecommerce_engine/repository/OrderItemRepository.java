package com.ecommerceengine.ecommerce_engine.repository;

import com.ecommerceengine.ecommerce_engine.model.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
}

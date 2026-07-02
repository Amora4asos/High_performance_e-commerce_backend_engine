package com.ecommerceengine.ecommerce_engine.controller;

import com.ecommerceengine.ecommerce_engine.annotation.CircuitBreakerEnabled;
import com.ecommerceengine.ecommerce_engine.annotation.RateLimited;
import com.ecommerceengine.ecommerce_engine.model.Order;
import com.ecommerceengine.ecommerce_engine.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @PostMapping
    @RateLimited(capacity = 20, refillTokens = 20, refillDuration = 1)
    @CircuitBreakerEnabled(failureThreshold = 5, recoveryTimeout = 30000)
    public ResponseEntity<?> createOrder(
            @RequestParam Long userId,
            @RequestParam Long productId,
            @RequestParam Integer quantity,
            @RequestParam(defaultValue = "false") boolean usePessimisticLock) {

        try {
            Order order = orderService.createOrder(userId, productId, quantity, usePessimisticLock);
            return ResponseEntity.ok("تم إنشاء الطلب بنجاح! رقم الطلب: " + order.getId()
                    + " | المبلغ: " + order.getTotalAmount()
                    + " | Locking: " + (usePessimisticLock ? "Pessimistic" : "Optimistic"));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @PostMapping("/checkout/{cartId}")
    @RateLimited(capacity = 15, refillTokens = 15, refillDuration = 1)
    @CircuitBreakerEnabled(failureThreshold = 5, recoveryTimeout = 30000)
    public ResponseEntity<?> checkoutFromCart(
            @PathVariable Long cartId,
            @RequestParam(defaultValue = "false") boolean usePessimisticLock) {

        try {
            Order order = orderService.checkoutFromCart(cartId, usePessimisticLock);
            return ResponseEntity.ok("تم إتمام الطلب بنجاح! رقم الطلب: " + order.getId()
                    + " | المبلغ: " + order.getTotalAmount()
                    + " | Locking: " + (usePessimisticLock ? "Pessimistic" : "Optimistic"));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<?> getUserOrders(@PathVariable Long userId) {
        try {
            List<Order> orders = orderService.getOrdersByUserId(userId);
            return ResponseEntity.ok(orders);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}

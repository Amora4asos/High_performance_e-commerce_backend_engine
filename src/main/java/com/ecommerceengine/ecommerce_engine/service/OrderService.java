package com.ecommerceengine.ecommerce_engine.service;

import com.ecommerceengine.ecommerce_engine.model.*;
import com.ecommerceengine.ecommerce_engine.repository.OrderItemRepository;
import com.ecommerceengine.ecommerce_engine.repository.OrderRepository;
import com.ecommerceengine.ecommerce_engine.repository.ProductRepository;
import com.ecommerceengine.ecommerce_engine.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Recover;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {

    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductService productService;
    private final CartService cartService;
    private final RabbitTemplate rabbitTemplate;

    @Transactional
    @Retryable(
            retryFor = {ObjectOptimisticLockingFailureException.class},
            maxAttempts = 5,
            backoff = @Backoff(delay = 200, multiplier = 2, maxDelay = 2000)
    )
    public Order createOrder(Long userId, Long productId, Integer requestedQuantity) {
        log.info("Thread {} -> [Attempt] بدء إنشاء الطلب المباشر للمستخدم {}", Thread.currentThread().getName(), userId);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("المستخدم غير موجود"));

        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new RuntimeException("المنتج غير موجود"));

        if (product.getStockQuantity() < requestedQuantity) {
            throw new RuntimeException("الكمية المطلوبة غير متوفرة في المخزون!");
        }

        BigDecimal totalPrice = product.getPrice().multiply(BigDecimal.valueOf(requestedQuantity));
        if (user.getBalance() < totalPrice.doubleValue()) {
            throw new RuntimeException("رصيد المستخدم غير كافٍ لإتمام الشراء");
        }

        // خصم المخزون أولاً (مع Retry تلقائي عند Race Condition بسبب @Retryable على الطريقة)
        product.setStockQuantity(product.getStockQuantity() - requestedQuantity);
        productRepository.save(product);
        productService.clearProductCache(productId);
        log.info("Thread {} -> تم خصم {} من مخزون المنتج {}", Thread.currentThread().getName(), requestedQuantity, productId);

        // خصم الرصيد
        user.setBalance(user.getBalance() - totalPrice.doubleValue());
        userRepository.save(user);

        Order order = new Order();
        order.setUser(user);
        order.setStatus(Order.OrderStatus.COMPLETED);

        OrderItem item = new OrderItem();
        item.setProduct(product);
        item.setQuantity(requestedQuantity);
        item.setPriceAtPurchase(product.getPrice());

        List<OrderItem> items = new ArrayList<>();
        items.add(item);
        order.setItems(items);

        order.setTotalAmount(totalPrice);

        Order savedOrder = orderRepository.save(order);

        publishOrderEvent(savedOrder);
        log.info("Thread {} -> تم إنشاء الطلب رقم {} بنجاح بعد محاولات Retry", Thread.currentThread().getName(), savedOrder.getId());

        return savedOrder;
    }

    @Recover
    public Order recoverCreateOrder(ObjectOptimisticLockingFailureException ex, Long userId, Long productId, Integer requestedQuantity) {
        log.error("Thread {} -> [RECOVER] فشل إنشاء الطلب بعد 5 محاولات. المستخدم: {}, المنتج: {}. السبب: {}",
                Thread.currentThread().getName(), userId, productId, ex.getMessage());
        throw new RuntimeException("عذراً، حدث تعارض متكرر أثناء تحديث المخزون. الرجاء المحاولة لاحقاً.");
    }

    @Transactional
    @Retryable(
            retryFor = {ObjectOptimisticLockingFailureException.class},
            maxAttempts = 5,
            backoff = @Backoff(delay = 200, multiplier = 2, maxDelay = 2000)
    )
    public Order checkoutFromCart(Long cartId, boolean usePessimisticLock) {
        log.info("Thread {} -> [Attempt] بدء checkout من السلة {} (PessimisticLock={})",
                Thread.currentThread().getName(), cartId, usePessimisticLock);

        Cart cart = cartService.getCartById(cartId);
        if (cart.getStatus() != Cart.CartStatus.ACTIVE) {
            throw new RuntimeException("السلة غير نشطة أو تم تحويلها مسبقاً");
        }
        if (cart.getItems() == null || cart.getItems().isEmpty()) {
            throw new RuntimeException("السلة فارغة");
        }

        User user = userRepository.findById(cart.getUser().getId())
                .orElseThrow(() -> new RuntimeException("المستخدم غير موجود"));

        BigDecimal totalAmount = BigDecimal.ZERO;
        List<OrderItem> orderItems = new ArrayList<>();

        for (CartItem cartItem : cart.getItems()) {
            Product product;
            if (usePessimisticLock) {
                // استخدام Pessimistic Locking - لا يحتاج Retry
                product = productRepository.findByIdWithLock(cartItem.getProduct().getId())
                        .orElseThrow(() -> new RuntimeException("المنتج غير موجود"));
            } else {
                // استخدام Optimistic Locking - قد يحتاج Retry
                product = productRepository.findById(cartItem.getProduct().getId())
                        .orElseThrow(() -> new RuntimeException("المنتج غير موجود"));
            }

            if (product.getStockQuantity() < cartItem.getQuantity()) {
                throw new RuntimeException("المنتج " + product.getName() + " غير متوفر بالكمية المطلوبة");
            }

            product.setStockQuantity(product.getStockQuantity() - cartItem.getQuantity());

            try {
                productRepository.save(product);
            } catch (ObjectOptimisticLockingFailureException ex) {
                log.warn("Thread {} -> Race Condition على المنتج {} أثناء checkout. سيتم إعادة المحاولة تلقائياً.",
                        Thread.currentThread().getName(), product.getId());
                throw ex; // سيتم التقاطه بواسطة @Retryable وإعادة المحاولة
            }

            productService.clearProductCache(product.getId());

            OrderItem orderItem = new OrderItem();
            orderItem.setProduct(product);
            orderItem.setQuantity(cartItem.getQuantity());
            orderItem.setPriceAtPurchase(product.getPrice());
            orderItems.add(orderItem);

            totalAmount = totalAmount.add(product.getPrice().multiply(BigDecimal.valueOf(cartItem.getQuantity())));
        }

        if (user.getBalance() < totalAmount.doubleValue()) {
            throw new RuntimeException("رصيد المستخدم غير كافٍ لإتمام الشراء. المطلوب: " + totalAmount + " | المتاح: " + user.getBalance());
        }

        user.setBalance(user.getBalance() - totalAmount.doubleValue());
        userRepository.save(user);

        Order order = new Order();
        order.setUser(user);
        order.setStatus(Order.OrderStatus.COMPLETED);
        order.setItems(orderItems);
        order.setTotalAmount(totalAmount);

        Order savedOrder = orderRepository.save(order);

        cartService.markCartAsConverted(cartId);
        publishOrderEvent(savedOrder);

        log.info("Thread {} -> تم إتمام الطلب رقم {} من السلة {} بنجاح بعد محاولات. المبلغ: {}",
                Thread.currentThread().getName(), savedOrder.getId(), cartId, totalAmount);

        return savedOrder;
    }

    @Recover
    public Order recoverCheckoutFromCart(ObjectOptimisticLockingFailureException ex, Long cartId, boolean usePessimisticLock) {
        log.error("Thread {} -> [RECOVER] فشل checkout من السلة {} بعد 5 محاولات. السبب: {}",
                Thread.currentThread().getName(), cartId, ex.getMessage());
        throw new RuntimeException("عذراً، حدث تعارض متكرر أثناء تحديث المخزون أثناء checkout. الرجاء المحاولة لاحقاً.");
    }

    @Transactional(readOnly = true)
    public List<Order> getOrdersByUserId(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("المستخدم غير موجود"));
        return orderRepository.findByUserId(userId);
    }

    private void publishOrderEvent(Order order) {
        try {
            rabbitTemplate.convertAndSend("order.exchange", "order.created", order.getId().toString());
            log.info("تم إرسال حدث إنشاء الطلب {} إلى RabbitMQ", order.getId());
        } catch (Exception e) {
            log.warn("فشل إرسال حدث الطلب إلى RabbitMQ: {}", e.getMessage());
        }
    }
}

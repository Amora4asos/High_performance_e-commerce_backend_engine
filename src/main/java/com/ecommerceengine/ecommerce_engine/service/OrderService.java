package com.ecommerceengine.ecommerce_engine.service;

import com.ecommerceengine.ecommerce_engine.model.*;
import com.ecommerceengine.ecommerce_engine.repository.OrderItemRepository;
import com.ecommerceengine.ecommerce_engine.repository.OrderRepository;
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

    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final InventoryService inventoryService;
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
        return createOrder(userId, productId, requestedQuantity, false);
    }

    @Transactional
    @Retryable(
            retryFor = {ObjectOptimisticLockingFailureException.class},
            maxAttempts = 5,
            backoff = @Backoff(delay = 200, multiplier = 2, maxDelay = 2000)
    )
    public Order createOrder(Long userId, Long productId, Integer requestedQuantity, boolean usePessimisticLock) {
        log.info("Thread {} -> [Attempt] إنشاء طلب | مستخدم: {} | منتج: {} | قفل: {}",
                Thread.currentThread().getName(), userId, productId,
                usePessimisticLock ? "PESSIMISTIC" : "OPTIMISTIC");

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("المستخدم غير موجود"));

        Product product = inventoryService.loadProductForStockUpdate(productId, usePessimisticLock);
        inventoryService.ensureStockAvailable(product, requestedQuantity);

        BigDecimal totalPrice = product.getPrice().multiply(BigDecimal.valueOf(requestedQuantity));
        if (user.getBalance() < totalPrice.doubleValue()) {
            throw new RuntimeException("رصيد المستخدم غير كافٍ لإتمام الشراء");
        }

        product = inventoryService.deductStock(product, requestedQuantity);

        user.setBalance(user.getBalance() - totalPrice.doubleValue());
        userRepository.save(user);

        Order order = buildOrder(user, product, requestedQuantity, totalPrice);
        Order savedOrder = orderRepository.save(order);

        publishOrderEvent(savedOrder);
        log.info("Thread {} -> تم إنشاء الطلب رقم {} | قفل: {}",
                Thread.currentThread().getName(), savedOrder.getId(),
                usePessimisticLock ? "PESSIMISTIC" : "OPTIMISTIC");

        return savedOrder;
    }

    @Recover
    public Order recoverCreateOrder(ObjectOptimisticLockingFailureException ex, Long userId, Long productId,
                                    Integer requestedQuantity) {
        return recoverCreateOrder(ex, userId, productId, requestedQuantity, false);
    }

    @Recover
    public Order recoverCreateOrder(ObjectOptimisticLockingFailureException ex, Long userId, Long productId,
                                    Integer requestedQuantity, boolean usePessimisticLock) {
        log.error("Thread {} -> [RECOVER] فشل إنشاء الطلب بعد 5 محاولات. المستخدم: {}, المنتج: {}",
                Thread.currentThread().getName(), userId, productId);
        throw new RuntimeException("عذراً، حدث تعارض متكرر أثناء تحديث المخزون. الرجاء المحاولة لاحقاً.");
    }

    @Transactional
    @Retryable(
            retryFor = {ObjectOptimisticLockingFailureException.class},
            maxAttempts = 5,
            backoff = @Backoff(delay = 200, multiplier = 2, maxDelay = 2000)
    )
    public Order checkoutFromCart(Long cartId, boolean usePessimisticLock) {
        log.info("Thread {} -> [Attempt] checkout من السلة {} | قفل: {}",
                Thread.currentThread().getName(), cartId,
                usePessimisticLock ? "PESSIMISTIC" : "OPTIMISTIC");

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
            Product product = inventoryService.loadProductForStockUpdate(
                    cartItem.getProduct().getId(), usePessimisticLock);
            inventoryService.ensureStockAvailable(product, cartItem.getQuantity());
            product = inventoryService.deductStock(product, cartItem.getQuantity());

            OrderItem orderItem = new OrderItem();
            orderItem.setProduct(product);
            orderItem.setQuantity(cartItem.getQuantity());
            orderItem.setPriceAtPurchase(product.getPrice());
            orderItems.add(orderItem);

            totalAmount = totalAmount.add(
                    product.getPrice().multiply(BigDecimal.valueOf(cartItem.getQuantity())));
        }

        if (user.getBalance() < totalAmount.doubleValue()) {
            throw new RuntimeException("رصيد المستخدم غير كافٍ لإتمام الشراء. المطلوب: "
                    + totalAmount + " | المتاح: " + user.getBalance());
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

        log.info("Thread {} -> تم checkout الطلب {} من السلة {}",
                Thread.currentThread().getName(), savedOrder.getId(), cartId);

        return savedOrder;
    }

    @Recover
    public Order recoverCheckoutFromCart(ObjectOptimisticLockingFailureException ex, Long cartId,
                                         boolean usePessimisticLock) {
        log.error("Thread {} -> [RECOVER] فشل checkout من السلة {} بعد 5 محاولات",
                Thread.currentThread().getName(), cartId);
        throw new RuntimeException(
                "عذراً، حدث تعارض متكرر أثناء تحديث المخزون أثناء checkout. الرجاء المحاولة لاحقاً.");
    }

    @Transactional(readOnly = true)
    public List<Order> getOrdersByUserId(Long userId) {
        userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("المستخدم غير موجود"));
        return orderRepository.findByUserId(userId);
    }

    private Order buildOrder(User user, Product product, int quantity, BigDecimal totalPrice) {
        Order order = new Order();
        order.setUser(user);
        order.setStatus(Order.OrderStatus.COMPLETED);

        OrderItem item = new OrderItem();
        item.setProduct(product);
        item.setQuantity(quantity);
        item.setPriceAtPurchase(product.getPrice());

        List<OrderItem> items = new ArrayList<>();
        items.add(item);
        order.setItems(items);
        order.setTotalAmount(totalPrice);
        return order;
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

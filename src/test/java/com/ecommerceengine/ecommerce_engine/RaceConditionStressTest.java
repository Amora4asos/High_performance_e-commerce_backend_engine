package com.ecommerceengine.ecommerce_engine;

import com.ecommerceengine.ecommerce_engine.model.Product;
import com.ecommerceengine.ecommerce_engine.model.User;
import com.ecommerceengine.ecommerce_engine.repository.ProductRepository;
import com.ecommerceengine.ecommerce_engine.repository.UserRepository;
import com.ecommerceengine.ecommerce_engine.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class RaceConditionStressTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private UserRepository userRepository;

    private static final int CONCURRENT_USERS = 10;
    private static final int INITIAL_STOCK = 5;

    @BeforeEach
    @Transactional
    void setup() {
        productRepository.deleteAll();
        userRepository.deleteAll();

        Product product = new Product();
        product.setName("Test iPhone");
        product.setPrice(new java.math.BigDecimal("1000"));
        product.setStockQuantity(INITIAL_STOCK);
        product.setVersion(0);
        productRepository.save(product);

        for (int i = 1; i <= CONCURRENT_USERS; i++) {
            User user = new User();
            user.setUsername("user" + i);
            user.setEmail("user" + i + "@test.com");
            user.setPassword("pass123");
            user.setBalance(10000.0);
            userRepository.save(user);
        }
    }

    @Test
    void testConcurrentPurchases_ShouldPreventOverselling() throws InterruptedException {
        ExecutorService executor = Executors.newFixedThreadPool(CONCURRENT_USERS);
        CountDownLatch latch = new CountDownLatch(CONCURRENT_USERS);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);

        for (int i = 1; i <= CONCURRENT_USERS; i++) {
            final Long userId = (long) i;
            final Long productId = 1L;

            executor.submit(() -> {
                try {
                    orderService.createOrder(userId, productId, 1);
                    successCount.incrementAndGet();
                } catch (Exception e) {
                    failureCount.incrementAndGet();
                    System.out.println("Thread " + Thread.currentThread().getName() + " failed: " + e.getMessage());
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await();
        executor.shutdown();

        Product finalProduct = productRepository.findById(1L).orElseThrow();

        System.out.println("=== RACE CONDITION TEST RESULTS ===");
        System.out.println("Initial Stock: " + INITIAL_STOCK);
        System.out.println("Concurrent Users: " + CONCURRENT_USERS);
        System.out.println("Successful Orders: " + successCount.get());
        System.out.println("Failed Orders: " + failureCount.get());
        System.out.println("Final Stock: " + finalProduct.getStockQuantity());

        assertEquals(INITIAL_STOCK, successCount.get() + finalProduct.getStockQuantity(),
                "إجمالي الطلبات الناجحة + المخزون المتبقي يجب أن يساوي المخزون الابتدائي (لا يمكن بيع أكثر من الموجود!)");

        assertTrue(finalProduct.getStockQuantity() >= 0,
                "المخزون لا يمكن أن يصبح سالباً! Race Condition تمت معالجته.");

        assertEquals(CONCURRENT_USERS, successCount.get() + failureCount.get(),
                "جميع المحاولات يجب أن تُحسم إما نجاح أو فشل");
    }
}

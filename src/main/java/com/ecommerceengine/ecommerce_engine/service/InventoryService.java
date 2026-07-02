package com.ecommerceengine.ecommerce_engine.service;

import com.ecommerceengine.ecommerce_engine.model.Product;
import com.ecommerceengine.ecommerce_engine.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class InventoryService {

    private final ProductRepository productRepository;
    private final ProductService productService;

    @Transactional(readOnly = true)
    public Product loadProductForStockUpdate(Long productId, boolean usePessimisticLock) {
        if (usePessimisticLock) {
            log.debug("تحميل المنتج {} بقفل تشاؤمي (PESSIMISTIC_WRITE)", productId);
            return productRepository.findByIdWithLock(productId)
                    .orElseThrow(() -> new RuntimeException("المنتج غير موجود"));
        }
        log.debug("تحميل المنتج {} بقفل تفاؤلي (@Version)", productId);
        return productRepository.findById(productId)
                .orElseThrow(() -> new RuntimeException("المنتج غير موجود"));
    }

    public void ensureStockAvailable(Product product, int quantity) {
        if (product.getStockQuantity() < quantity) {
            throw new RuntimeException("الكمية المطلوبة غير متوفرة في المخزون!");
        }
    }

    @Transactional
    public Product deductStock(Product product, int quantity) {
        ensureStockAvailable(product, quantity);
        product.setStockQuantity(product.getStockQuantity() - quantity);

        try {
            Product saved = productRepository.save(product);
            productService.clearProductCache(product.getId());
            productService.clearPopularProductsCache();
            log.info("خصم {} من مخزون المنتج {}", quantity, product.getId());
            return saved;
        } catch (ObjectOptimisticLockingFailureException ex) {
            log.warn("تعارض تفاؤلي على مخزون المنتج {} — سيتم إعادة المحاولة عبر @Retryable", product.getId());
            throw ex;
        }
    }

    @Transactional
    public Product deductStock(Long productId, int quantity, boolean usePessimisticLock) {
        Product product = loadProductForStockUpdate(productId, usePessimisticLock);
        return deductStock(product, quantity);
    }
}

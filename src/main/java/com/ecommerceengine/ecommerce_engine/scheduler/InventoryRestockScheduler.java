package com.ecommerceengine.ecommerce_engine.scheduler;

import com.ecommerceengine.ecommerce_engine.model.Product;
import com.ecommerceengine.ecommerce_engine.repository.ProductRepository;
import com.ecommerceengine.ecommerce_engine.service.ProductService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class InventoryRestockScheduler {

    private final ProductRepository productRepository;
    private final ProductService productService;

    @Scheduled(fixedRate = 60000)
    @Transactional
    public void restockItems() {
        log.info("[Batch Job] بدء جرد المنتجات وإعادة شحن المخزون...");

        List<Product> lowStockProducts = productRepository.findAll().stream()
                .filter(p -> p.getStockQuantity() < 10)
                .toList();

        if (lowStockProducts.isEmpty()) {
            log.info("[Batch Job] لا توجد منتجات بحاجة لإعادة شحن");
            return;
        }

        for (Product product : lowStockProducts) {
            int oldStock = product.getStockQuantity();
            int newStock = oldStock + 50;
            product.setStockQuantity(newStock);
            productRepository.save(product);
            productService.clearProductCache(product.getId());
            productService.clearPopularProductsCache();
            log.info("[Batch Job] تم إعادة شحن المنتج {} من {} إلى {}", product.getName(), oldStock, newStock);
        }

        log.info("[Batch Job] تم إعادة شحن {} منتجات بنجاح", lowStockProducts.size());
    }
}

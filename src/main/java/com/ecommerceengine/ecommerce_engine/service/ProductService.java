package com.ecommerceengine.ecommerce_engine.service;

import com.ecommerceengine.ecommerce_engine.model.Product;
import com.ecommerceengine.ecommerce_engine.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProductService {

    private final ProductRepository productRepository;

    @Cacheable(value = "products", key = "#id")
    public Product getProductById(Long id) {
        log.info("جلب المنتج من قاعدة البيانات (Database Hit) - المنتج: {}", id);
        return productRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("المنتج غير موجود"));
    }

    @CachePut(value = "products", key = "#id")
    public Product updateProductCache(Long id, Product updatedProduct) {
        return productRepository.save(updatedProduct);
    }

    @CacheEvict(value = "products", key = "#productId")
    public void clearProductCache(Long productId) {
        log.info("تم مسح المنتج من الكاش (Cache Evict) لأن المخزون تغير - المنتج: {}", productId);
    }

    public List<Product> getAllProducts() {
        log.info("جلب جميع المنتجات من قاعدة البيانات");
        return productRepository.findAll();
    }
}

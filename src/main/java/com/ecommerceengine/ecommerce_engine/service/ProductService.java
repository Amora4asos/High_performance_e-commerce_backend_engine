package com.ecommerceengine.ecommerce_engine.service;

import com.ecommerceengine.ecommerce_engine.config.RedisCacheConfig;
import com.ecommerceengine.ecommerce_engine.model.Product;
import com.ecommerceengine.ecommerce_engine.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProductService {

    private final ProductRepository productRepository;
    private final CacheStampedePreventionService stampedePreventionService;

    @Value("${app.cache.popular-product-ids:1,2}")
    private String popularProductIds;


    @Cacheable(value = RedisCacheConfig.CACHE_PRODUCTS, key = "#id")
    public Product getProductById(Long id) {
        log.info("جلب المنتج من قاعدة البيانات (Database Hit) - المنتج: {}", id);

        return stampedePreventionService.getProductSafely(id);
    }

    @Cacheable(value = RedisCacheConfig.CACHE_POPULAR_PRODUCTS, key = "'all'")
    public List<Product> getPopularProducts() {
        log.info("جلب المنتجات الأكثر طلباً من قاعدة البيانات (Database Hit)");
        List<Long> ids = Arrays.stream(popularProductIds.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Long::parseLong)
                .toList();
        return productRepository.findAllById(ids);
    }

    @CachePut(value = RedisCacheConfig.CACHE_PRODUCTS, key = "#id")
    public Product updateProductCache(Long id, Product updatedProduct) {
        return productRepository.save(updatedProduct);
    }

    @CacheEvict(value = RedisCacheConfig.CACHE_PRODUCTS, key = "#productId")
    public void clearProductCache(Long productId) {
        log.info("تم مسح المنتج من Redis (Cache Evict) لأن المخزون تغير - المنتج: {}", productId);
    }

    @CacheEvict(value = RedisCacheConfig.CACHE_POPULAR_PRODUCTS, allEntries = true)
    public void clearPopularProductsCache() {
        log.info("تم مسح كاش المنتجات الشائعة من Redis");
    }

    public List<Product> getAllProducts() {
        log.info("جلب جميع المنتجات من قاعدة البيانات");
        return productRepository.findAll();
    }
}

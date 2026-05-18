package com.ecommerceengine.ecommerce_engine.service;

import com.ecommerceengine.ecommerce_engine.dto.AddToCartRequest;
import com.ecommerceengine.ecommerce_engine.model.Cart;
import com.ecommerceengine.ecommerce_engine.model.CartItem;
import com.ecommerceengine.ecommerce_engine.model.Product;
import com.ecommerceengine.ecommerce_engine.model.User;
import com.ecommerceengine.ecommerce_engine.repository.CartItemRepository;
import com.ecommerceengine.ecommerce_engine.repository.CartRepository;
import com.ecommerceengine.ecommerce_engine.repository.ProductRepository;
import com.ecommerceengine.ecommerce_engine.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class CartService {

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;

    @Transactional
    public synchronized Cart addToCart(AddToCartRequest request) {
        User user = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new RuntimeException("المستخدم غير موجود"));

        Product product = productRepository.findById(request.getProductId())
                .orElseThrow(() -> new RuntimeException("المنتج غير موجود"));

        if (product.getStockQuantity() < request.getQuantity()) {
            throw new RuntimeException("الكمية المطلوبة غير متوفرة في المخزون");
        }

        Cart cart = cartRepository.findByUserIdAndStatus(user.getId(), Cart.CartStatus.ACTIVE)
                .orElseGet(() -> {
                    Cart newCart = new Cart();
                    newCart.setUser(user);
                    newCart.setStatus(Cart.CartStatus.ACTIVE);
                    newCart.setItems(new ArrayList<>());
                    return cartRepository.save(newCart);
                });

        Optional<CartItem> existingItem = cartItemRepository.findByCartIdAndProductId(cart.getId(), product.getId());

        if (existingItem.isPresent()) {
            CartItem item = existingItem.get();
            int newQuantity = item.getQuantity() + request.getQuantity();
            if (product.getStockQuantity() < newQuantity) {
                throw new RuntimeException("الكمية الإجمالية في السلة تتجاوز المخزون المتاح");
            }
            item.setQuantity(newQuantity);
            cartItemRepository.save(item);
            log.info("تم تحديث كمية المنتج {} في السلة إلى {}", product.getName(), newQuantity);
        } else {
            CartItem newItem = new CartItem();
            newItem.setCart(cart);
            newItem.setProduct(product);
            newItem.setQuantity(request.getQuantity());
            newItem.setPriceAtAdd(product.getPrice());
            cart.getItems().add(newItem);
            cartItemRepository.save(newItem);
            log.info("تم إضافة المنتج {} إلى السلة", product.getName());
        }

        return cartRepository.findById(cart.getId()).orElse(cart);
    }

    @Transactional(readOnly = true)
    public Cart getCartByUserId(Long userId) {
        return cartRepository.findByUserIdAndStatus(userId, Cart.CartStatus.ACTIVE)
                .orElseThrow(() -> new RuntimeException("لا توجد سلة نشطة لهذا المستخدم"));
    }

    @Transactional(readOnly = true)
    public Cart getCartById(Long cartId) {
        return cartRepository.findById(cartId)
                .orElseThrow(() -> new RuntimeException("السلة غير موجودة"));
    }

    @Transactional
    public void removeCartItem(Long cartId, Long itemId) {
        Cart cart = cartRepository.findById(cartId)
                .orElseThrow(() -> new RuntimeException("السلة غير موجودة"));

        CartItem item = cartItemRepository.findById(itemId)
                .orElseThrow(() -> new RuntimeException("العنصر غير موجود"));

        cart.getItems().remove(item);
        cartItemRepository.delete(item);
        log.info("تم حذف العنصر {} من السلة {}", itemId, cartId);
    }

    @Transactional
    public synchronized void markCartAsConverted(Long cartId) {
        Cart cart = cartRepository.findById(cartId)
                .orElseThrow(() -> new RuntimeException("السلة غير موجودة"));
        cart.setStatus(Cart.CartStatus.CONVERTED);
        cartRepository.save(cart);
        log.info("تم تحويل السلة {} إلى طلب", cartId);
    }
}

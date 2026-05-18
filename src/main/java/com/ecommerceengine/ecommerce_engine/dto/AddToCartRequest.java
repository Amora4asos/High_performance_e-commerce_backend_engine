package com.ecommerceengine.ecommerce_engine.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AddToCartRequest {

    @NotNull(message = "معرف المستخدم مطلوب")
    private Long userId;

    @NotNull(message = "معرف المنتج مطلوب")
    private Long productId;

    @NotNull(message = "الكمية مطلوبة")
    @Min(value = 1, message = "الكمية يجب أن تكون 1 على الأقل")
    private Integer quantity;
}

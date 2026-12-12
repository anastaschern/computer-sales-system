package by.bsuir.computersales.common.dto;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Данные для создания нового товара.
 */
public record CreateProductData(
        Long categoryId,
        String manufacturer,
        String model,
        String productName,
        String specification,
        BigDecimal price,
        int stockQuantity
) implements Serializable {

    private static final long serialVersionUID = 1L;
}
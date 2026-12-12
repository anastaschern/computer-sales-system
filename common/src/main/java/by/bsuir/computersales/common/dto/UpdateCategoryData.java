package by.bsuir.computersales.common.dto;

import by.bsuir.computersales.common.model.ProductType;

import java.io.Serializable;

/**
 * Данные для изменения существующей категории.
 */
public record UpdateCategoryData(
        Long categoryId,
        String categoryName,
        String description,
        ProductType productType
) implements Serializable {

    private static final long serialVersionUID = 1L;
}
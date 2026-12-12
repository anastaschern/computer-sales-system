package by.bsuir.computersales.common.dto;

import by.bsuir.computersales.common.model.ProductType;

import java.io.Serializable;

/**
 * Данные для создания новой категории товаров.
 */
public record CreateCategoryData(
        String categoryName,
        String description,
        ProductType productType
) implements Serializable {

    private static final long serialVersionUID = 1L;
}
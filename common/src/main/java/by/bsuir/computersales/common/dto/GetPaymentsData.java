package by.bsuir.computersales.common.dto;

import java.io.Serializable;

public record GetPaymentsData(
        Long saleId,
        Long applicationId
) implements Serializable {

    public GetPaymentsData {
        if (saleId != null && saleId <= 0) {
            throw new IllegalArgumentException(
                    "Идентификатор продажи должен быть положительным"
            );
        }

        if (applicationId != null && applicationId <= 0) {
            throw new IllegalArgumentException(
                    "Идентификатор заявки должен быть положительным"
            );
        }

        if (saleId != null && applicationId != null) {
            throw new IllegalArgumentException(
                    "Можно указать только продажу или заявку"
            );
        }
    }
}
package by.bsuir.computersales.common.dto;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Данные для создания заявки на рассрочку.
 */
public record CreateInstallmentApplicationData(
        Long saleId,
        int termMonths,
        BigDecimal downPaymentAmount
) implements Serializable {

    public CreateInstallmentApplicationData {
        if (saleId == null || saleId <= 0) {
            throw new IllegalArgumentException(
                    "Идентификатор продажи должен быть положительным"
            );
        }

        if (termMonths <= 0) {
            throw new IllegalArgumentException(
                    "Срок рассрочки должен быть положительным"
            );
        }

        if (downPaymentAmount == null
                || downPaymentAmount.signum() < 0) {
            throw new IllegalArgumentException(
                    "Первоначальный взнос не может быть отрицательным"
            );
        }
    }
}
package by.bsuir.computersales.common.dto;

import by.bsuir.computersales.common.model.PaymentMethod;
import by.bsuir.computersales.common.model.PaymentPurpose;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Данные для регистрации платежа.
 */
public record RegisterPaymentData(
        Long saleId,
        Long applicationId,
        Integer paymentNumber,
        LocalDateTime paymentDate,
        BigDecimal amount,
        PaymentMethod paymentMethod,
        PaymentPurpose paymentPurpose,
        String referenceNumber
) implements Serializable {

    public RegisterPaymentData {
        if (saleId == null || saleId <= 0) {
            throw new IllegalArgumentException(
                    "Идентификатор продажи должен быть положительным"
            );
        }

        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException(
                    "Сумма платежа должна быть положительной"
            );
        }

        if (paymentDate == null) {
            throw new IllegalArgumentException(
                    "Дата платежа обязательна"
            );
        }

        if (paymentMethod == null || paymentPurpose == null) {
            throw new IllegalArgumentException(
                    "Способ и назначение платежа обязательны"
            );
        }

        if (paymentPurpose == PaymentPurpose.FULL_PAYMENT) {
            if (applicationId != null || paymentNumber != null) {
                throw new IllegalArgumentException(
                        "Полная оплата не должна содержать данные заявки и графика"
                );
            }
        } else if (paymentPurpose == PaymentPurpose.DOWN_PAYMENT) {
            if (applicationId == null || applicationId <= 0
                    || paymentNumber != null) {
                throw new IllegalArgumentException(
                        "Для первоначального взноса укажи заявку без номера платежа"
                );
            }
        } else if (paymentPurpose == PaymentPurpose.INSTALLMENT_PAYMENT) {
            if (applicationId == null || applicationId <= 0
                    || paymentNumber == null || paymentNumber <= 0) {
                throw new IllegalArgumentException(
                        "Для платежа по графику нужны заявка и номер платежа"
                );
            }
        }

        if (referenceNumber != null && referenceNumber.isBlank()) {
            referenceNumber = null;
        }
    }
}
package by.bsuir.computersales.common.dto;

import by.bsuir.computersales.common.model.InstallmentApplicationStatus;

import java.io.Serializable;

/**
 * Данные для рассмотрения заявки на рассрочку.
 */
public record ReviewApplicationData(
        Long applicationId,
        InstallmentApplicationStatus decisionStatus,
        String decisionReason
) implements Serializable {

    public ReviewApplicationData {
        if (applicationId == null || applicationId <= 0) {
            throw new IllegalArgumentException(
                    "Идентификатор заявки должен быть положительным"
            );
        }

        if (decisionStatus == null
                || (decisionStatus != InstallmentApplicationStatus.APPROVED
                && decisionStatus != InstallmentApplicationStatus.REJECTED
                && decisionStatus != InstallmentApplicationStatus.RETURNED)) {
            throw new IllegalArgumentException(
                    "Недопустимый результат рассмотрения заявки"
            );
        }

        if ((decisionStatus == InstallmentApplicationStatus.REJECTED
                || decisionStatus == InstallmentApplicationStatus.RETURNED)
                && (decisionReason == null || decisionReason.isBlank())) {
            throw new IllegalArgumentException(
                    "Для отклонения или возврата заявки необходимо указать причину"
            );
        }
    }
}

package by.bsuir.computersales.common.dto;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Параметры запроса на формирование отчёта.
 */
public class ReportRequestData implements Serializable {

    private static final long serialVersionUID = 1L;

    private final ReportType reportType;
    private final LocalDate startDate;
    private final LocalDate endDate;

    public ReportRequestData(
            ReportType reportType,
            LocalDate startDate,
            LocalDate endDate
    ) {
        this.reportType = Objects.requireNonNull(
                reportType,
                "Тип отчёта не должен быть null"
        );

        if (reportType == ReportType.SALES_BY_PERIOD) {
            Objects.requireNonNull(
                    startDate,
                    "Начальная дата обязательна для отчёта по продажам"
            );
            Objects.requireNonNull(
                    endDate,
                    "Конечная дата обязательна для отчёта по продажам"
            );

            if (endDate.isBefore(startDate)) {
                throw new IllegalArgumentException(
                        "Конечная дата не может быть раньше начальной"
                );
            }
        }

        this.startDate = startDate;
        this.endDate = endDate;
    }

    public ReportType getReportType() {
        return reportType;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }
}

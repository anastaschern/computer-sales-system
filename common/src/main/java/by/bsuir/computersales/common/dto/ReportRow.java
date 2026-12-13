
package by.bsuir.computersales.common.dto;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Одна строка результата отчёта.
 *
 * name — название объекта;
 * details — дополнительная информация;
 * quantity — количество;
 * amount — денежная сумма.
 */
public class ReportRow implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String name;
    private final String details;
    private final long quantity;
    private final BigDecimal amount;

    public ReportRow(
            String name,
            String details,
            long quantity,
            BigDecimal amount
    ) {
        this.name = name;
        this.details = details;
        this.quantity = quantity;
        this.amount = amount;
    }

    public String getName() {
        return name;
    }

    public String getDetails() {
        return details;
    }

    public long getQuantity() {
        return quantity;
    }

    public BigDecimal getAmount() {
        return amount;
    }
}

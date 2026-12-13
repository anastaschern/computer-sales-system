
package by.bsuir.computersales.common.dto;

/**
 * Виды формируемых отчётов.
 */
public enum ReportType {

    /** Продажи за указанный период. */
    SALES_BY_PERIOD,

    /** Текущие остатки товаров на складе. */
    PRODUCT_STOCK,

    /** Количество заявок на рассрочку по статусам. */
    INSTALLMENT_APPLICATIONS_BY_STATUS
}

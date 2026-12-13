
package by.bsuir.computersales.server.service;

import by.bsuir.computersales.common.dto.ReportRequestData;
import by.bsuir.computersales.common.dto.ReportRow;
import by.bsuir.computersales.common.dto.ReportType;
import by.bsuir.computersales.common.model.InstallmentApplication;
import by.bsuir.computersales.common.model.InstallmentApplicationStatus;
import by.bsuir.computersales.common.model.Product;
import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.model.Sale;
import by.bsuir.computersales.common.model.User;
import by.bsuir.computersales.server.exception.BusinessRuleException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Сервис формирования отчётов системы.
 *
 * Проверяет права пользователя и формирует отчёты
 * по продажам, складским остаткам и заявкам на рассрочку.
 */
public class ReportService {

    private final SaleService saleService;
    private final ProductService productService;
    private final InstallmentService installmentService;

    public ReportService(
            SaleService saleService,
            ProductService productService,
            InstallmentService installmentService
    ) {
        this.saleService = Objects.requireNonNull(
                saleService,
                "SaleService не должен быть null"
        );
        this.productService = Objects.requireNonNull(
                productService,
                "ProductService не должен быть null"
        );
        this.installmentService = Objects.requireNonNull(
                installmentService,
                "InstallmentService не должен быть null"
        );
    }

    /**
     * Формирует отчёт с учётом роли пользователя.
     */
    public List<ReportRow> generateReport(
            ReportRequestData request,
            User user
    ) {
        if (request == null) {
            throw new BusinessRuleException(
                    "Параметры отчёта не должны быть null"
            );
        }

        RoleType roleType = getRoleType(user);

        return switch (request.getReportType()) {
            case SALES_BY_PERIOD ->
                    generateSalesReport(request, user, roleType);

            case PRODUCT_STOCK ->
                    generateProductStockReport();

            case INSTALLMENT_APPLICATIONS_BY_STATUS ->
                    generateInstallmentStatusReport(roleType);
        };
    }

    private List<ReportRow> generateSalesReport(
            ReportRequestData request,
            User user,
            RoleType roleType
    ) {
        if (roleType != RoleType.ADMIN
                && roleType != RoleType.SALES_MANAGER) {
            throw new BusinessRuleException(
                    "У пользователя нет доступа к отчёту по продажам"
            );
        }

        LocalDate startDate = request.getStartDate();
        LocalDate endDate = request.getEndDate();

        if (startDate == null || endDate == null
                || endDate.isBefore(startDate)) {
            throw new BusinessRuleException(
                    "Некорректный период формирования отчёта"
            );
        }

        List<Sale> sales;

        if (roleType == RoleType.SALES_MANAGER) {
            if (user.getUserId() == null) {
                throw new BusinessRuleException(
                        "Не удалось определить сотрудника"
                );
            }

            sales = saleService.findByUserId(user.getUserId());
        } else {
            sales = saleService.findAll();
        }

        List<ReportRow> rows = new ArrayList<>();

        for (Sale sale : sales) {
            LocalDate saleDate = sale.getSaleDate().toLocalDate();

            if (saleDate.isBefore(startDate)
                    || saleDate.isAfter(endDate)) {
                continue;
            }

            String details = "Дата: " + saleDate
                    + "; статус: " + sale.getStatus()
                    + "; тип оплаты: " + sale.getPaymentType()
                    + "; покупатель: " + sale.getCustomer();

            rows.add(new ReportRow(
                    "Продажа №" + sale.getSaleId(),
                    details,
                    sale.getItems().stream()
                        .mapToLong(item -> item.getQuantity())
                        .sum(),
                    sale.getTotalAmount()
            ));
        }

        return rows;
    }


    private List<ReportRow> generateProductStockReport() {
        List<Product> products = productService.findAll();
        List<ReportRow> rows = new ArrayList<>();

        for (Product product : products) {
            String details = product.getManufacturer()
                    + " " + product.getModel()
                    + "; активен: "
                    + (product.isActive() ? "да" : "нет");

            BigDecimal stockValue = product.getPrice().multiply(
                    BigDecimal.valueOf(product.getStockQuantity())
            );

            rows.add(new ReportRow(
                    product.getProductName(),
                    details,
                    product.getStockQuantity(),
                    stockValue
            ));
        }

        return rows;
    }

    private String getStatusDescription(
            InstallmentApplicationStatus status
    ) {
        return switch (status) {
            case CREATED -> "Создана";
            case ON_REVIEW -> "На рассмотрении";
            case APPROVED -> "Одобрена";
            case REJECTED -> "Отклонена";
            case RETURNED -> "Возвращена на доработку";
            case IN_PROGRESS -> "В процессе погашения";
            case COMPLETED -> "Завершена";
        };
    }
    private List<ReportRow> generateInstallmentStatusReport(
            RoleType roleType
    ) {
        if (roleType != RoleType.ADMIN
                && roleType != RoleType.INSTALLMENT_SPECIALIST) {
            throw new BusinessRuleException(
                    "У пользователя нет доступа к отчёту по заявкам на рассрочку"
            );
        }

        Map<InstallmentApplicationStatus, Long> counts =
                new EnumMap<>(InstallmentApplicationStatus.class);

        for (InstallmentApplicationStatus status
                : InstallmentApplicationStatus.values()) {
            counts.put(status, 0L);
        }

        List<InstallmentApplication> applications =
                installmentService.findAllApplications();

        for (InstallmentApplication application : applications) {
            InstallmentApplicationStatus status =
                    application.getStatus();

            counts.merge(status, 1L, Long::sum);
        }

        List<ReportRow> rows = new ArrayList<>();

        for (InstallmentApplicationStatus status
                : InstallmentApplicationStatus.values()) {
            rows.add(new ReportRow(
                    status.name(),
                    getStatusDescription(status),
                    counts.get(status),
                    BigDecimal.ZERO
            ));
        }

        return rows;
    }

    private RoleType getRoleType(User user) {
        if (user == null
                || user.getRole() == null
                || user.getRole().getRoleType() == null) {
            throw new BusinessRuleException(
                    "Не удалось определить роль пользователя"
            );
        }

        return user.getRole().getRoleType();
    }
}

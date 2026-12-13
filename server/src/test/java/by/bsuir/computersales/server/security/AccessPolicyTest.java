package by.bsuir.computersales.server.security;

import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.protocol.RequestType;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class AccessPolicyTest {

    @Test
    void shouldEnforcePermissionsForEveryRoleAndOperation() {
        Object[][] cases = {
                // Каталог товаров.
                {RequestType.GET_PRODUCTS, RoleType.ADMIN, true},
                {RequestType.GET_PRODUCTS, RoleType.SALES_MANAGER, true},
                {RequestType.GET_PRODUCTS, RoleType.INSTALLMENT_SPECIALIST, true},

                {RequestType.GET_PRODUCT_BY_ID, RoleType.ADMIN, true},
                {RequestType.GET_PRODUCT_BY_ID, RoleType.SALES_MANAGER, true},
                {RequestType.GET_PRODUCT_BY_ID, RoleType.INSTALLMENT_SPECIALIST, true},

                // Просмотр категорий доступен всем ролям.
                {RequestType.GET_CATEGORIES, RoleType.ADMIN, true},
                {RequestType.GET_CATEGORIES, RoleType.SALES_MANAGER, true},
                {RequestType.GET_CATEGORIES, RoleType.INSTALLMENT_SPECIALIST, true},

                // Управление товарами — только администратор.
                {RequestType.CREATE_PRODUCT, RoleType.ADMIN, true},
                {RequestType.CREATE_PRODUCT, RoleType.SALES_MANAGER, false},
                {RequestType.CREATE_PRODUCT, RoleType.INSTALLMENT_SPECIALIST, false},

                {RequestType.UPDATE_PRODUCT, RoleType.ADMIN, true},
                {RequestType.UPDATE_PRODUCT, RoleType.SALES_MANAGER, false},
                {RequestType.UPDATE_PRODUCT, RoleType.INSTALLMENT_SPECIALIST, false},

                {RequestType.DEACTIVATE_PRODUCT, RoleType.ADMIN, true},
                {RequestType.DEACTIVATE_PRODUCT, RoleType.SALES_MANAGER, false},
                {RequestType.DEACTIVATE_PRODUCT, RoleType.INSTALLMENT_SPECIALIST, false},

                // Управление категориями — только администратор.
                {RequestType.CREATE_CATEGORY, RoleType.ADMIN, true},
                {RequestType.CREATE_CATEGORY, RoleType.SALES_MANAGER, false},
                {RequestType.CREATE_CATEGORY, RoleType.INSTALLMENT_SPECIALIST, false},

                {RequestType.UPDATE_CATEGORY, RoleType.ADMIN, true},
                {RequestType.UPDATE_CATEGORY, RoleType.SALES_MANAGER, false},
                {RequestType.UPDATE_CATEGORY, RoleType.INSTALLMENT_SPECIALIST, false},

                // Покупатели.
                {RequestType.GET_CUSTOMERS, RoleType.ADMIN, true},
                {RequestType.GET_CUSTOMERS, RoleType.SALES_MANAGER, true},
                {RequestType.GET_CUSTOMERS, RoleType.INSTALLMENT_SPECIALIST, false},

                {RequestType.GET_CUSTOMER_BY_ID, RoleType.ADMIN, true},
                {RequestType.GET_CUSTOMER_BY_ID, RoleType.SALES_MANAGER, true},
                {RequestType.GET_CUSTOMER_BY_ID, RoleType.INSTALLMENT_SPECIALIST, false},

                {RequestType.CREATE_CUSTOMER, RoleType.ADMIN, true},
                {RequestType.CREATE_CUSTOMER, RoleType.SALES_MANAGER, true},
                {RequestType.CREATE_CUSTOMER, RoleType.INSTALLMENT_SPECIALIST, false},

                {RequestType.UPDATE_CUSTOMER, RoleType.ADMIN, true},
                {RequestType.UPDATE_CUSTOMER, RoleType.SALES_MANAGER, true},
                {RequestType.UPDATE_CUSTOMER, RoleType.INSTALLMENT_SPECIALIST, false},

                // Продажи.
                {RequestType.GET_SALES, RoleType.ADMIN, false},
                {RequestType.GET_SALES, RoleType.SALES_MANAGER, true},
                {RequestType.GET_SALES, RoleType.INSTALLMENT_SPECIALIST, true},

                {RequestType.GET_SALE_BY_ID, RoleType.ADMIN, false},
                {RequestType.GET_SALE_BY_ID, RoleType.SALES_MANAGER, true},
                {RequestType.GET_SALE_BY_ID, RoleType.INSTALLMENT_SPECIALIST, true},

                {RequestType.CREATE_SALE, RoleType.ADMIN, false},
                {RequestType.CREATE_SALE, RoleType.SALES_MANAGER, true},
                {RequestType.CREATE_SALE, RoleType.INSTALLMENT_SPECIALIST, false},

                // Заявки.
                {RequestType.CREATE_INSTALLMENT_APPLICATION, RoleType.ADMIN, false},
                {RequestType.CREATE_INSTALLMENT_APPLICATION, RoleType.SALES_MANAGER, true},
                {RequestType.CREATE_INSTALLMENT_APPLICATION, RoleType.INSTALLMENT_SPECIALIST, false},

                {RequestType.GET_INSTALLMENT_APPLICATIONS, RoleType.ADMIN, false},
                {RequestType.GET_INSTALLMENT_APPLICATIONS, RoleType.SALES_MANAGER, true},
                {RequestType.GET_INSTALLMENT_APPLICATIONS, RoleType.INSTALLMENT_SPECIALIST, true},

                {RequestType.GET_INSTALLMENT_APPLICATION_BY_ID, RoleType.ADMIN, false},
                {RequestType.GET_INSTALLMENT_APPLICATION_BY_ID, RoleType.SALES_MANAGER, true},
                {RequestType.GET_INSTALLMENT_APPLICATION_BY_ID, RoleType.INSTALLMENT_SPECIALIST, true},

                {RequestType.REVIEW_APPLICATION, RoleType.ADMIN, false},
                {RequestType.REVIEW_APPLICATION, RoleType.SALES_MANAGER, false},
                {RequestType.REVIEW_APPLICATION, RoleType.INSTALLMENT_SPECIALIST, true},

                // Графики и платежи.
                {RequestType.GET_PAYMENT_SCHEDULE, RoleType.ADMIN, false},
                {RequestType.GET_PAYMENT_SCHEDULE, RoleType.SALES_MANAGER, true},
                {RequestType.GET_PAYMENT_SCHEDULE, RoleType.INSTALLMENT_SPECIALIST, true},

                {RequestType.REGISTER_PAYMENT, RoleType.ADMIN, false},
                {RequestType.REGISTER_PAYMENT, RoleType.SALES_MANAGER, true},
                {RequestType.REGISTER_PAYMENT, RoleType.INSTALLMENT_SPECIALIST, false},

                {RequestType.GET_PAYMENTS, RoleType.ADMIN, false},
                {RequestType.GET_PAYMENTS, RoleType.SALES_MANAGER, true},
                {RequestType.GET_PAYMENTS, RoleType.INSTALLMENT_SPECIALIST, true},

                // Просмотр журнала аудита — только администратор.
                {RequestType.GET_AUDIT_LOG, RoleType.ADMIN, true},
                {RequestType.GET_AUDIT_LOG, RoleType.SALES_MANAGER, false},
                {RequestType.GET_AUDIT_LOG, RoleType.INSTALLMENT_SPECIALIST, false},

                // Формирование отчётов разрешено всем ролям.
// Доступ к конкретному виду отчёта проверяет ReportService.
                {RequestType.GENERATE_REPORT, RoleType.ADMIN, true},
                {RequestType.GENERATE_REPORT, RoleType.SALES_MANAGER, true},
                {RequestType.GENERATE_REPORT, RoleType.INSTALLMENT_SPECIALIST, true},

                // Управление пользователями — только администратор.
                {RequestType.GET_USERS, RoleType.ADMIN, true},
                {RequestType.GET_USERS, RoleType.SALES_MANAGER, false},
                {RequestType.GET_USERS, RoleType.INSTALLMENT_SPECIALIST, false},

                {RequestType.GET_USER_BY_ID, RoleType.ADMIN, true},
                {RequestType.GET_USER_BY_ID, RoleType.SALES_MANAGER, false},
                {RequestType.GET_USER_BY_ID, RoleType.INSTALLMENT_SPECIALIST, false},

                {RequestType.CREATE_USER, RoleType.ADMIN, true},
                {RequestType.CREATE_USER, RoleType.SALES_MANAGER, false},
                {RequestType.CREATE_USER, RoleType.INSTALLMENT_SPECIALIST, false},

                {RequestType.UPDATE_USER, RoleType.ADMIN, true},
                {RequestType.UPDATE_USER, RoleType.SALES_MANAGER, false},
                {RequestType.UPDATE_USER, RoleType.INSTALLMENT_SPECIALIST, false},

                {RequestType.BLOCK_USER, RoleType.ADMIN, true},
                {RequestType.BLOCK_USER, RoleType.SALES_MANAGER, false},
                {RequestType.BLOCK_USER, RoleType.INSTALLMENT_SPECIALIST, false}
        };

        for (Object[] testCase : cases) {
            RequestType requestType = (RequestType) testCase[0];
            RoleType roleType = (RoleType) testCase[1];
            boolean expected = (boolean) testCase[2];

            assertEquals(
                    expected,
                    AccessPolicy.isAllowed(requestType, roleType),
                    () -> "Неверное право: " + roleType
                            + " -> " + requestType
            );
        }
    }

    @Test
    void shouldDenyUnsupportedOperations() {

        assertFalse(
                AccessPolicy.isAllowed(
                        RequestType.DISCONNECT,
                        RoleType.ADMIN
                )
        );
    }

    @Test
    void shouldDenyNullArguments() {
        assertFalse(AccessPolicy.isAllowed(null, RoleType.ADMIN));

        assertFalse(
                AccessPolicy.isAllowed(
                        RequestType.GET_PRODUCTS,
                        null
                )
        );
    }

    @Test
    void shouldDenyEveryNotImplementedOperationForAllRoles() {
        Set<RequestType> implementedRequests = Set.of(
                RequestType.GET_PRODUCTS,
                RequestType.GET_PRODUCT_BY_ID,
                RequestType.CREATE_PRODUCT,
                RequestType.UPDATE_PRODUCT,
                RequestType.DEACTIVATE_PRODUCT,
                RequestType.GET_CATEGORIES,
                RequestType.GET_AUDIT_LOG,
                RequestType.GENERATE_REPORT,
                RequestType.CREATE_CATEGORY,
                RequestType.UPDATE_CATEGORY,
                RequestType.GET_USERS,
                RequestType.GET_USER_BY_ID,
                RequestType.CREATE_USER,
                RequestType.UPDATE_USER,
                RequestType.BLOCK_USER,
                RequestType.GET_CUSTOMERS,
                RequestType.GET_CUSTOMER_BY_ID,
                RequestType.CREATE_CUSTOMER,
                RequestType.UPDATE_CUSTOMER,

                RequestType.GET_SALES,
                RequestType.GET_SALE_BY_ID,
                RequestType.CREATE_SALE,

                RequestType.CREATE_INSTALLMENT_APPLICATION,
                RequestType.GET_INSTALLMENT_APPLICATIONS,
                RequestType.GET_INSTALLMENT_APPLICATION_BY_ID,
                RequestType.REVIEW_APPLICATION,

                RequestType.GET_PAYMENT_SCHEDULE,
                RequestType.REGISTER_PAYMENT,
                RequestType.GET_PAYMENTS
        );

        for (RequestType requestType : RequestType.values()) {
            if (implementedRequests.contains(requestType)) {
                continue;
            }

            for (RoleType roleType : RoleType.values()) {
                assertFalse(
                        AccessPolicy.isAllowed(requestType, roleType),
                        () -> "Нереализованная операция не должна быть разрешена: "
                                + roleType + " -> " + requestType
                );
            }
        }
    }
}
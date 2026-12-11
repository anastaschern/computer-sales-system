package by.bsuir.computersales.server.security;

import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.protocol.RequestType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import java.util.Set;

class AccessPolicyTest {

    @Test
    void shouldEnforcePermissionsForEveryRoleAndOperation() {
        Object[][] cases = {
                // Каталог.
                {RequestType.GET_PRODUCTS, RoleType.ADMIN, true},
                {RequestType.GET_PRODUCTS, RoleType.SALES_MANAGER, true},
                {RequestType.GET_PRODUCTS, RoleType.INSTALLMENT_SPECIALIST, true},

                {RequestType.GET_PRODUCT_BY_ID, RoleType.ADMIN, true},
                {RequestType.GET_PRODUCT_BY_ID, RoleType.SALES_MANAGER, true},
                {RequestType.GET_PRODUCT_BY_ID, RoleType.INSTALLMENT_SPECIALIST, true},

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
                {RequestType.GET_PAYMENTS, RoleType.INSTALLMENT_SPECIALIST, true}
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
                        RequestType.CREATE_PRODUCT,
                        RoleType.ADMIN
                )
        );

        assertFalse(
                AccessPolicy.isAllowed(
                        RequestType.GET_USERS,
                        RoleType.ADMIN
                )
        );

        assertFalse(
                AccessPolicy.isAllowed(
                        RequestType.DISCONNECT,
                        RoleType.ADMIN
                )
        );
    }

    @Test
    void shouldDenyNullArguments() {
        assertFalse(
                AccessPolicy.isAllowed(null, RoleType.ADMIN)
        );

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
                RequestType.GET_CUSTOMERS,
                RequestType.GET_CUSTOMER_BY_ID,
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
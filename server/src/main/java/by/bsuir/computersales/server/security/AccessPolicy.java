package by.bsuir.computersales.server.security;

import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.protocol.RequestType;

import java.util.Map;
import java.util.Set;

/**
 * Централизованная политика доступа к операциям сервера.
 */
public final class AccessPolicy {

    private static final Map<RequestType, Set<RoleType>> PERMISSIONS =
            Map.ofEntries(
                    // Покупатели: просмотр разрешён администратору и менеджеру.
                    Map.entry(
                            RequestType.GET_CUSTOMERS,
                            Set.of(
                                    RoleType.ADMIN,
                                    RoleType.SALES_MANAGER
                            )
                    ),
                    Map.entry(
                            RequestType.GET_CUSTOMER_BY_ID,
                            Set.of(
                                    RoleType.ADMIN,
                                    RoleType.SALES_MANAGER
                            )
                    ),
                    // Создание и изменение покупателей.
                    Map.entry(
                            RequestType.CREATE_CUSTOMER,
                            Set.of(
                                    RoleType.ADMIN,
                                    RoleType.SALES_MANAGER
                            )
                    ),
                    Map.entry(
                            RequestType.UPDATE_CUSTOMER,
                            Set.of(
                                    RoleType.ADMIN,
                                    RoleType.SALES_MANAGER
                            )
                    ),
                    // Каталог доступен всем трём ролям.
                    Map.entry(
                            RequestType.GET_PRODUCTS,
                            Set.of(
                                    RoleType.ADMIN,
                                    RoleType.SALES_MANAGER,
                                    RoleType.INSTALLMENT_SPECIALIST
                            )
                    ),
                    Map.entry(
                            RequestType.GET_PRODUCT_BY_ID,
                            Set.of(
                                    RoleType.ADMIN,
                                    RoleType.SALES_MANAGER,
                                    RoleType.INSTALLMENT_SPECIALIST
                            )
                    ),

                                        // Просмотр категорий доступен всем ролям.
                    Map.entry(
                            RequestType.GET_CATEGORIES,
                            Set.of(
                                    RoleType.ADMIN,
                                    RoleType.SALES_MANAGER,
                                    RoleType.INSTALLMENT_SPECIALIST
                            )
                    ),
                    // Управление товарами и категориями — только ADMIN.
                    Map.entry(
                            RequestType.CREATE_PRODUCT,
                            Set.of(RoleType.ADMIN)
                    ),
                    Map.entry(
                            RequestType.UPDATE_PRODUCT,
                            Set.of(RoleType.ADMIN)
                    ),
                    Map.entry(
                            RequestType.DEACTIVATE_PRODUCT,
                            Set.of(RoleType.ADMIN)
                    ),
                    Map.entry(
                            RequestType.CREATE_CATEGORY,
                            Set.of(RoleType.ADMIN)
                    ),
                    Map.entry(
                            RequestType.UPDATE_CATEGORY,
                            Set.of(RoleType.ADMIN)
                    ),
// Продажи: менеджер — свои, специалист — только
                    // продажи, связанные с заявками.
                    Map.entry(
                            RequestType.GET_SALES,
                            Set.of(
                                    RoleType.SALES_MANAGER,
                                    RoleType.INSTALLMENT_SPECIALIST
                            )
                    ),
                    Map.entry(
                            RequestType.GET_SALE_BY_ID,
                            Set.of(
                                    RoleType.SALES_MANAGER,
                                    RoleType.INSTALLMENT_SPECIALIST
                            )
                    ),
                    Map.entry(
                            RequestType.CREATE_SALE,
                            Set.of(RoleType.SALES_MANAGER)
                    ),

                    // Заявки на рассрочку.
                    Map.entry(
                            RequestType.CREATE_INSTALLMENT_APPLICATION,
                            Set.of(RoleType.SALES_MANAGER)
                    ),
                    Map.entry(
                            RequestType.GET_INSTALLMENT_APPLICATIONS,
                            Set.of(
                                    RoleType.SALES_MANAGER,
                                    RoleType.INSTALLMENT_SPECIALIST
                            )
                    ),
                    Map.entry(
                            RequestType.GET_INSTALLMENT_APPLICATION_BY_ID,
                            Set.of(
                                    RoleType.SALES_MANAGER,
                                    RoleType.INSTALLMENT_SPECIALIST
                            )
                    ),
                    Map.entry(
                            RequestType.REVIEW_APPLICATION,
                            Set.of(RoleType.INSTALLMENT_SPECIALIST)
                    ),


                    // Графики и платежи.
                    Map.entry(
                            RequestType.GET_PAYMENT_SCHEDULE,
                            Set.of(
                                    RoleType.SALES_MANAGER,
                                    RoleType.INSTALLMENT_SPECIALIST
                            )
                    ),
                    Map.entry(
                            RequestType.REGISTER_PAYMENT,
                            Set.of(RoleType.SALES_MANAGER)
                    ),
                    Map.entry(
                            RequestType.GET_PAYMENTS,
                            Set.of(
                                    RoleType.SALES_MANAGER,
                                    RoleType.INSTALLMENT_SPECIALIST
                            )
                    ),
                    // Просмотр журнала аудита — только администратор.
                    Map.entry(
                            RequestType.GET_AUDIT_LOG,
                            Set.of(RoleType.ADMIN)
                    ),

                    // Формирование отчётов — доступно всем ролям;
// конкретные виды отчётов проверяются в ReportService.
                    Map.entry(
                            RequestType.GENERATE_REPORT,
                            Set.of(
                                    RoleType.ADMIN,
                                    RoleType.SALES_MANAGER,
                                    RoleType.INSTALLMENT_SPECIALIST
                            )
                    ),

                    // Управление пользователями — только администратор.
                    Map.entry(
                            RequestType.GET_USERS,
                            Set.of(RoleType.ADMIN)
                    ),
                    Map.entry(
                            RequestType.GET_USER_BY_ID,
                            Set.of(RoleType.ADMIN)
                    ),
                    Map.entry(
                            RequestType.CREATE_USER,
                            Set.of(RoleType.ADMIN)
                    ),
                    Map.entry(
                            RequestType.UPDATE_USER,
                            Set.of(RoleType.ADMIN)
                    ),
                    Map.entry(
                            RequestType.BLOCK_USER,
                            Set.of(RoleType.ADMIN)
                    )
            );

    private AccessPolicy() {
    }

    /**
     * Проверяет, разрешена ли операция указанной роли.
     * Неизвестные и ещё не реализованные операции запрещены.
     */
    public static boolean isAllowed(
            RequestType requestType,
            RoleType roleType
    ) {
        if (requestType == null || roleType == null) {
            return false;
        }

        return PERMISSIONS
                .getOrDefault(requestType, Set.of())
                .contains(roleType);
    }

    /**
     * Возвращает неизменяемый набор ролей для операции.
     */
    public static Set<RoleType> getAllowedRoles(
            RequestType requestType
    ) {
        if (requestType == null) {
            return Set.of();
        }

        return PERMISSIONS.getOrDefault(requestType, Set.of());
    }
}
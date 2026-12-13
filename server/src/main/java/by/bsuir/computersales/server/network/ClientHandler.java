
package by.bsuir.computersales.server.network;

import by.bsuir.computersales.common.model.Customer;
import by.bsuir.computersales.server.dao.CustomerDao;
import by.bsuir.computersales.common.dto.CreateSaleData;
import by.bsuir.computersales.common.dto.CreateUserData;
import by.bsuir.computersales.common.dto.LoginRequestData;
import by.bsuir.computersales.common.dto.LoginResult;
import by.bsuir.computersales.common.dto.SaleItemData;
import by.bsuir.computersales.common.model.PaymentType;
import by.bsuir.computersales.common.protocol.ErrorCode;
import by.bsuir.computersales.common.protocol.Request;
import by.bsuir.computersales.common.protocol.RequestType;
import by.bsuir.computersales.common.protocol.Response;
import by.bsuir.computersales.server.exception.AppException;
import by.bsuir.computersales.server.exception.AuthenticationException;
import by.bsuir.computersales.server.service.AuthService;
import by.bsuir.computersales.server.dao.ProductDao;
import by.bsuir.computersales.common.model.Product;
import by.bsuir.computersales.common.model.Category;
import by.bsuir.computersales.server.dao.UserDao;
import by.bsuir.computersales.server.service.SaleService;
import by.bsuir.computersales.server.service.InstallmentService;
import by.bsuir.computersales.server.service.PaymentService;
import by.bsuir.computersales.common.model.Sale;
import by.bsuir.computersales.common.dto.CreateInstallmentApplicationData;
import by.bsuir.computersales.common.dto.GetPaymentsData;
import by.bsuir.computersales.common.dto.RegisterPaymentData;
import by.bsuir.computersales.common.dto.ReviewApplicationData;
import by.bsuir.computersales.common.model.InstallmentApplication;
import by.bsuir.computersales.common.model.InstallmentApplicationStatus;
import by.bsuir.computersales.common.model.Payment;
import by.bsuir.computersales.common.model.PaymentMethod;
import by.bsuir.computersales.common.model.PaymentPurpose;
import by.bsuir.computersales.common.model.PaymentScheduleItem;
import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.model.User;
import by.bsuir.computersales.common.dto.CreateCustomerData;
import by.bsuir.computersales.common.dto.UpdateCustomerData;
import by.bsuir.computersales.common.dto.CreateProductData;
import by.bsuir.computersales.common.dto.UpdateProductData;
import by.bsuir.computersales.common.dto.CreateCategoryData;
import by.bsuir.computersales.common.dto.UpdateCategoryData;
import by.bsuir.computersales.server.service.CustomerService;
import by.bsuir.computersales.server.service.ProductService;
import by.bsuir.computersales.server.service.CategoryService;
import by.bsuir.computersales.server.exception.BusinessRuleException;
import by.bsuir.computersales.server.exception.ValidationException;
import by.bsuir.computersales.server.security.AccessPolicy;
import by.bsuir.computersales.common.dto.UpdateUserData;
import by.bsuir.computersales.server.service.UserService;
import by.bsuir.computersales.server.service.AuditService;
import by.bsuir.computersales.common.model.AuditEvent;
import by.bsuir.computersales.common.dto.ReportRequestData;
import by.bsuir.computersales.common.dto.ReportType;
import by.bsuir.computersales.common.dto.ReportRow;
import by.bsuir.computersales.server.service.ReportService;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.List;
import java.util.ArrayList;
import java.io.EOFException;
import java.io.IOException;
import java.io.InvalidClassException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.net.SocketException;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.Objects;

/**
 * Обрабатывает соединение с одним клиентом.
 *
 * Каждый экземпляр ClientHandler выполняется
 * в отдельном потоке серверного пула.
 */
public class ClientHandler implements Runnable {

    private static final Logger LOGGER =
            Logger.getLogger(ClientHandler.class.getName());

    private static final long MAX_DEPTH = 20;
    private static final long MAX_REFERENCES = 1_000;
    private static final long MAX_BYTES = 1_048_576;
    private static final long MAX_ARRAY_LENGTH = 10_000;

    private final Socket clientSocket;
    private final AuthService authService;
    private final ProductDao productDao;
    private final CustomerDao customerDao;
    private final UserDao userDao;
    private final SaleService saleService;
    private final InstallmentService installmentService;
    private final PaymentService paymentService;
    private final CustomerService customerService;
    private final ProductService productService;
    private final CategoryService categoryService;
    private final UserService userService;
    private final AuditService auditService;
    private final ReportService reportService;

    private volatile boolean running = true;


    public ClientHandler(Socket clientSocket) {
        this(
                clientSocket,
                null, null, null, null,
                null, null, null, null,
                null, null
        );
    }

    public ClientHandler(
            Socket clientSocket,
            AuthService authService
    ) {
        this(
                clientSocket,
                authService,
                null, null, null,
                null, null, null, null,
                null, null
        );
    }

    public ClientHandler(
            Socket clientSocket,
            AuthService authService,
            ProductDao productDao
    ) {
        this(
                clientSocket,
                authService,
                productDao,
                null, null,
                null, null, null, null,
                null, null
        );
    }

    /**
     * Старый конструктор сохранён для совместимости с тестами.
     */
    public ClientHandler(
            Socket clientSocket,
            AuthService authService,
            ProductDao productDao,
            UserDao userDao,
            SaleService saleService,
            InstallmentService installmentService,
            PaymentService paymentService
    ) {
        this(
                clientSocket,
                authService,
                productDao,
                null,
                userDao,
                saleService,
                installmentService,
                paymentService,
                null,
                null,
                null
        );
    }

    /**
     * Конструктор с DAO покупателей.
     */
    public ClientHandler(
            Socket clientSocket,
            AuthService authService,
            ProductDao productDao,
            CustomerDao customerDao,
            UserDao userDao,
            SaleService saleService,
            InstallmentService installmentService,
            PaymentService paymentService
    ) {
        this(
                clientSocket,
                authService,
                productDao,
                customerDao,
                userDao,
                saleService,
                installmentService,
                paymentService,
                null,
                null,
                null
        );
    }

    /**
     * Конструктор с сервисом покупателей.
     */
    public ClientHandler(
            Socket clientSocket,
            AuthService authService,
            ProductDao productDao,
            CustomerDao customerDao,
            UserDao userDao,
            SaleService saleService,
            InstallmentService installmentService,
            PaymentService paymentService,
            CustomerService customerService
    ) {
        this(
                clientSocket,
                authService,
                productDao,
                customerDao,
                userDao,
                saleService,
                installmentService,
                paymentService,
                customerService,
                null,
                null
        );
    }

    /**
     * Полный конструктор со всеми DAO и сервисами.
     */
    public ClientHandler(
            Socket clientSocket,
            AuthService authService,
            ProductDao productDao,
            CustomerDao customerDao,
            UserDao userDao,
            SaleService saleService,
            InstallmentService installmentService,
            PaymentService paymentService,
            CustomerService customerService,
            ProductService productService,
            CategoryService categoryService
    ) {
        this(
                clientSocket,
                authService,
                productDao,
                customerDao,
                userDao,
                saleService,
                installmentService,
                paymentService,
                customerService,
                productService,
                categoryService,
                null
        );
    }

    /**
     * Полный конструктор со всеми DAO и сервисами,
     * включая сервис управления пользователями.
     *
     * Сохранён для совместимости со старыми вызовами.
     */
    public ClientHandler(
            Socket clientSocket,
            AuthService authService,
            ProductDao productDao,
            CustomerDao customerDao,
            UserDao userDao,
            SaleService saleService,
            InstallmentService installmentService,
            PaymentService paymentService,
            CustomerService customerService,
            ProductService productService,
            CategoryService categoryService,
            UserService userService
    ) {
        this(
                clientSocket,
                authService,
                productDao,
                customerDao,
                userDao,
                saleService,
                installmentService,
                paymentService,
                customerService,
                productService,
                categoryService,
                userService,
                null
        );
    }

    /**
     * Полный конструктор со всеми сервисами приложения.
     *
     * Сохранён для совместимости со старыми вызовами.
     */
    public ClientHandler(
            Socket clientSocket,
            AuthService authService,
            ProductDao productDao,
            CustomerDao customerDao,
            UserDao userDao,
            SaleService saleService,
            InstallmentService installmentService,
            PaymentService paymentService,
            CustomerService customerService,
            ProductService productService,
            CategoryService categoryService,
            UserService userService,
            AuditService auditService
    ) {
        this(
                clientSocket,
                authService,
                productDao,
                customerDao,
                userDao,
                saleService,
                installmentService,
                paymentService,
                customerService,
                productService,
                categoryService,
                userService,
                auditService,
                null
        );
    }

    /**
     * Полный конструктор со всеми сервисами приложения,
     * включая формирование отчётов.
     */
    public ClientHandler(
            Socket clientSocket,
            AuthService authService,
            ProductDao productDao,
            CustomerDao customerDao,
            UserDao userDao,
            SaleService saleService,
            InstallmentService installmentService,
            PaymentService paymentService,
            CustomerService customerService,
            ProductService productService,
            CategoryService categoryService,
            UserService userService,
            AuditService auditService,
            ReportService reportService
    ) {
        if (clientSocket == null) {
            throw new IllegalArgumentException(
                    "Сокет клиента не должен быть null"
            );
        }

        this.clientSocket = clientSocket;
        this.authService = authService;
        this.productDao = productDao;
        this.customerDao = customerDao;
        this.userDao = userDao;
        this.saleService = saleService;
        this.installmentService = installmentService;
        this.paymentService = paymentService;
        this.customerService = customerService;
        this.productService = productService;
        this.categoryService = categoryService;
        this.userService = userService;
        this.auditService = auditService;
        this.reportService = reportService;
    }

    @Override
    public void run() {
        try (
                Socket socket = clientSocket;
                ObjectOutputStream output =
                        new ObjectOutputStream(socket.getOutputStream());
                ObjectInputStream input =
                        new ObjectInputStream(socket.getInputStream())
        ) {
            input.setObjectInputFilter(createInputFilter());

            LOGGER.log(Level.INFO, "Client connection opened: {0}", socket.getRemoteSocketAddress());

            while (running && !socket.isClosed()) {
                Object receivedObject;

                try {
                    receivedObject = input.readObject();
                } catch (EOFException | SocketException e) {
                    break;
                }

                if (!(receivedObject instanceof Request request)) {
                    break;
                }

                Response response = processRequest(request);

                output.writeObject(response);
                output.flush();
                output.reset();

                if (request.getType() == RequestType.DISCONNECT) {
                    break;
                }
            }

        } catch (InvalidClassException e) {
            LOGGER.log(
                    Level.WARNING,
                    "Rejected unsupported serialized object from client",
                    e
            );
        } catch (IOException e) {
            LOGGER.log(
                    Level.FINE,
                    "Client connection closed or interrupted",
                    e
            );
        } catch (ClassNotFoundException e) {
            LOGGER.log(
                    Level.WARNING,
                    "Received an object of an unknown class",
                    e
            );
        } finally {
            running = false;

            LOGGER.log(
                    Level.INFO,
                    "Client connection closed: {0}",
                    clientSocket.getRemoteSocketAddress()
            );
        }
    }



    /**
     * Создаёт фильтр входящих сериализованных объектов.
     */
    private ObjectInputFilter createInputFilter() {
        return filterInfo -> {
            if (filterInfo.depth() > MAX_DEPTH
                    || filterInfo.references() > MAX_REFERENCES
                    || filterInfo.streamBytes() > MAX_BYTES
                    || filterInfo.arrayLength() > MAX_ARRAY_LENGTH) {
                return ObjectInputFilter.Status.REJECTED;
            }

            Class<?> serialClass = filterInfo.serialClass();

            if (serialClass == null) {
                return ObjectInputFilter.Status.UNDECIDED;
            }

            if (serialClass == Request.class
                    || serialClass == RequestType.class
                    || serialClass == Enum.class
                    || serialClass == String.class
                    || serialClass == java.util.UUID.class
                    || serialClass == RoleType.class

                    || serialClass == LoginRequestData.class
                    || serialClass == CreateUserData.class
                    || serialClass == UpdateUserData.class
                    || serialClass == CreateSaleData.class
                    || serialClass == SaleItemData.class
                    || serialClass == CreateInstallmentApplicationData.class
                    || serialClass == ReviewApplicationData.class
                    || serialClass == CreateCustomerData.class
                    || serialClass == UpdateCustomerData.class
                    || serialClass == CreateProductData.class
                    || serialClass == UpdateProductData.class
                    || serialClass == CreateCategoryData.class
                    || serialClass == UpdateCategoryData.class
                    || serialClass == RegisterPaymentData.class
                    || serialClass == GetPaymentsData.class
                    || serialClass == ReportRequestData.class

                    || serialClass == PaymentType.class
                    || serialClass == PaymentMethod.class
                    || serialClass == PaymentPurpose.class
                    || serialClass == InstallmentApplicationStatus.class
                    || serialClass == ReportType.class

                    || serialClass == Long.class
                    || serialClass == Integer.class
                    || serialClass == Number.class
                    || serialClass == BigDecimal.class
                    || serialClass == BigInteger.class
                    || serialClass == byte[].class
                    || serialClass == java.io.Serializable[].class
                    || serialClass == java.time.LocalDate.class
                    || serialClass == java.time.LocalDateTime.class
                    || serialClass.getName().equals("java.time.Ser")
                    || serialClass.getName().equals("java.util.CollSer")

                    || serialClass == ArrayList.class
                    || serialClass == Object[].class) {

                return ObjectInputFilter.Status.ALLOWED;
            }

            return ObjectInputFilter.Status.REJECTED;
        };
    }



    /**
     * Обрабатывает запрос клиента.
     */
    private Response processRequest(Request request) {
        if (request.getType() == RequestType.DISCONNECT) {
            running = false;

            return Response.success(
                    request.getRequestId(),
                    "Соединение завершено.",
                    null
            );
        }

        // Старый конструктор оставлен для совместимости
        // с существующими тестами ClientHandler.
        if (authService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.BUSINESS_RULE,
                    "Обработка данного запроса пока не реализована."
            );
        }

        try {
            return switch (request.getType()) {
                case LOGIN -> processLogin(request);
                case LOGOUT -> processLogout(request);
                default -> processAuthenticatedRequest(request);
            };

        } catch (AuthenticationException e) {
            if (request.getType() == RequestType.LOGIN) {
                LOGGER.log(
                        Level.WARNING,
                        "Неудачная попытка авторизации."
                );
            }
            if (e.getErrorCode() == ErrorCode.AUTHENTICATION_REQUIRED) {
                return Response.unauthorized(
                        request.getRequestId(),
                        e.getErrorCode(),
                        e.getMessage()
                );
            }

            return Response.error(
                    request.getRequestId(),
                    e.getErrorCode(),
                    e.getMessage()
            );

        } catch (AppException e) {
            return Response.error(
                    request.getRequestId(),
                    e.getErrorCode(),
                    e.getMessage()
            );
        } catch (RuntimeException e) {
            LOGGER.log(
                    Level.SEVERE,
                    "Unexpected error while processing request: "
                            + request.getType(),
                    e
            );

            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Внутренняя ошибка сервера."
            );
        }
    }
    /**
     * Выполняет вход пользователя.
     */
    private Response processLogin(Request request) {
        if (!(request.getPayload() instanceof LoginRequestData loginData)) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Переданы некорректные данные для авторизации."
            );
        }

        LoginResult loginResult = authService.login(
                loginData.login(),
                loginData.password()
        );

        Long userId = loginResult.user().getUserId();

        publishAuditEvent(
                userId,
                "LOGIN",
                "USER",
                userId,
                "Успешная авторизация пользователя."
        );

        return Response.success(
                request.getRequestId(),
                "Авторизация выполнена успешно.",
                loginResult
        );
    }

    /**
     * Завершает пользовательскую сессию.
     */
    private Response processLogout(Request request) {
        String sessionToken = request.getSessionToken();

        if (sessionToken == null || sessionToken.isBlank()) {
            throw new AuthenticationException(
                    ErrorCode.AUTHENTICATION_REQUIRED,
                    "Для завершения сессии необходимо авторизоваться."
            );
        }

        Long userId = authService.getAuthenticatedUserId(sessionToken);

        authService.logout(sessionToken);

        publishAuditEvent(
                userId,
                "LOGOUT",
                "USER",
                userId,
                "Пользователь завершил сеанс."
        );

        return Response.success(
                request.getRequestId(),
                "Сеанс пользователя завершён.",
                null
        );
    }
    /**
     * Публикует событие аудита.
     *
     * Ошибка записи в журнал не должна отменять
     * уже успешно выполненную авторизацию или выход.
     */
    private void publishAuditEvent(
            Long userId,
            String action,
            String entityType,
            Long entityId,
            String details
    ) {
        if (auditService == null) {
            LOGGER.warning(
                    "Событие аудита не записано: сервис аудита недоступен."
            );
            return;
        }

        try {
            auditService.publishEvent(
                    userId,
                    action,
                    entityType,
                    entityId,
                    details
            );
        } catch (RuntimeException exception) {
            LOGGER.log(
                    Level.SEVERE,
                    "Не удалось записать событие аудита. Действие: " + action
                            + ", пользователь ID: " + userId,
                    exception
            );
        }
    }
    /**
     * Проверяет авторизацию перед обработкой остальных запросов.
     *
     * Идентификатор пользователя извлекается из серверной сессии.
     */
    private Response processAuthenticatedRequest(Request request) {
        String sessionToken = request.getSessionToken();

        if (sessionToken == null || sessionToken.isBlank()) {
            throw new AuthenticationException(
                    ErrorCode.AUTHENTICATION_REQUIRED,
                    "Для выполнения операции необходимо авторизоваться."
            );
        }

        Long authenticatedUserId =
                authService.getAuthenticatedUserId(sessionToken);

        if (authenticatedUserId == null) {
            throw new AuthenticationException(
                    ErrorCode.AUTHENTICATION_REQUIRED,
                    "Сессия пользователя недействительна или завершена."
            );
        }

        // Повторно загружаем сотрудника из БД при каждом запросе.
        User authenticatedUser = getAuthenticatedUser(authenticatedUserId);

        RoleType roleType = authenticatedUser.getRole() == null
                ? null
                : authenticatedUser.getRole().getRoleType();

        // Проверяем права централизованно.
        if (!AccessPolicy.isAllowed(request.getType(), roleType)) {
            LOGGER.log(
                    Level.WARNING,
                    "Отказано в доступе. Пользователь ID: {0}, роль: {1}, запрос: {2}",
                    new Object[]{authenticatedUserId, roleType, request.getType()}
            );
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.ACCESS_DENIED,
                    "Недостаточно прав для выполнения операции."
            );
        }

        return switch (request.getType()) {
            case GET_PRODUCTS ->
                    processGetProducts(request);
            case GET_PRODUCT_BY_ID ->
                    processGetProductById(request);
            case CREATE_PRODUCT ->
                    processCreateProduct(request, authenticatedUserId);
            case UPDATE_PRODUCT ->
                    processUpdateProduct(request, authenticatedUserId);
            case DEACTIVATE_PRODUCT ->
                    processDeactivateProduct(request, authenticatedUserId);
            case GET_CATEGORIES ->
                    processGetCategories(request);
            case CREATE_CATEGORY ->
                    processCreateCategory(request, authenticatedUserId);
            case UPDATE_CATEGORY ->
                    processUpdateCategory(request, authenticatedUserId);
            case GET_CUSTOMERS ->
                    processGetCustomers(request);
            case GET_CUSTOMER_BY_ID ->
                    processGetCustomerById(request);
            case CREATE_CUSTOMER ->
                    processCreateCustomer(request, authenticatedUserId);
            case UPDATE_CUSTOMER ->
                    processUpdateCustomer(request, authenticatedUserId);
            case GET_SALES ->
                    processGetSales(request, authenticatedUser);
            case GET_SALE_BY_ID ->
                    processGetSaleById(request, authenticatedUser);
            case CREATE_SALE ->
                    processCreateSale(request, authenticatedUser.getUserId());

            case CREATE_INSTALLMENT_APPLICATION ->
                    processCreateInstallmentApplication(request, authenticatedUser.getUserId());
            case GET_INSTALLMENT_APPLICATIONS ->
                    processGetInstallmentApplications(request, authenticatedUser);
            case GET_INSTALLMENT_APPLICATION_BY_ID ->
                    processGetInstallmentApplicationById(request, authenticatedUser);
            case REVIEW_APPLICATION ->
                    processReviewApplication(request, authenticatedUser.getUserId());

            case GET_PAYMENT_SCHEDULE ->
                    processGetPaymentSchedule(request, authenticatedUser);
            case REGISTER_PAYMENT ->
                    processRegisterPayment(request, authenticatedUser.getUserId());
            case GET_PAYMENTS ->
                    processGetPayments(request, authenticatedUser);
            case GET_USERS -> processGetUsers(request);
            case GET_USER_BY_ID -> processGetUserById(request);
            case CREATE_USER -> processCreateUser(request, authenticatedUserId);
            case UPDATE_USER -> processUpdateUser(request, authenticatedUserId);
            case BLOCK_USER -> processBlockUser(request, authenticatedUserId);
            case GET_AUDIT_LOG -> processGetAuditLog(request);
            case GENERATE_REPORT ->
                    processGenerateReport(request, authenticatedUser);

            default -> Response.error(
                    request.getRequestId(),
                    ErrorCode.BUSINESS_RULE,
                    "Обработка данного запроса пока не реализована."
            );
        };
    }
    /**
     * Возвращает список всех продаж.
     */
    private Response processGetSales(
            Request request,
            User authenticatedUser
    ) {
        if (saleService == null || installmentService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис продаж недоступен."
            );
        }

        List<Sale> sales = findAccessibleSales(authenticatedUser);

        return Response.success(
                request.getRequestId(),
                "Список продаж успешно получен.",
                (java.io.Serializable) new ArrayList<>(sales)
        );
    }

    private Response processGetSaleById(
            Request request,
            User authenticatedUser
    ) {
        if (saleService == null || installmentService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис продаж недоступен."
            );
        }

        if (!(request.getPayload() instanceof Long saleId)
                || saleId <= 0) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Передан некорректный идентификатор продажи."
            );
        }

        Optional<Sale> optionalSale = saleService.findById(saleId);

        if (optionalSale.isEmpty()) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.BUSINESS_RULE,
                    "Продажа с указанным идентификатором не найдена."
            );
        }

        Sale sale = optionalSale.get();

        if (!canAccessSale(sale, authenticatedUser)) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.ACCESS_DENIED,
                    "Нет доступа к указанной продаже."
            );
        }

        return Response.success(
                request.getRequestId(),
                "Продажа успешно найдена.",
                sale
        );
    }

    /**
     * Создаёт новую продажу от имени авторизованного сотрудника.
     */
    private Response processCreateSale(
            Request request,
            Long authenticatedUserId
    ) {
        if (saleService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис продаж недоступен."
            );
        }

        Object payload = request.getPayload();

        if (!(payload instanceof CreateSaleData saleData)) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Переданы некорректные данные для создания продажи."
            );
        }

        Long saleId = saleService.createSale(
                authenticatedUserId,
                saleData
        );

        publishAuditEvent(
                authenticatedUserId,
                "CREATE_SALE",
                "SALE",
                saleId,
                "Создана новая продажа."
        );

        return Response.success(
                request.getRequestId(),
                "Продажа успешно создана.",
                saleId
        );
    }

    /**
     * Создаёт заявку на рассрочку от имени авторизованного сотрудника.
     */
    private Response processCreateInstallmentApplication(
            Request request,
            Long authenticatedUserId
    ) {
        if (installmentService == null
                || saleService == null
                || userDao == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис рассрочки недоступен."
            );
        }

        if (!(request.getPayload()
                instanceof CreateInstallmentApplicationData data)) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Переданы некорректные данные заявки."
            );
        }

        User operator = getAuthenticatedUser(authenticatedUserId);

        if (!hasRole(
                operator,
                RoleType.SALES_MANAGER
        )) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.ACCESS_DENIED,
                    "Недостаточно прав для создания заявки."
            );
        }
        Optional<Sale> optionalSale =
                saleService.findById(data.saleId());

        if (optionalSale.isEmpty()) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.NOT_FOUND,
                    "Продажа не найдена."
            );
        }

        if (!canAccessSale(optionalSale.get(), operator)) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.ACCESS_DENIED,
                    "Нельзя создать заявку по чужой продаже."
            );
        }
        Long applicationId = installmentService.createApplication(
                data.saleId(),
                data.termMonths(),
                data.downPaymentAmount()
        );

        publishAuditEvent(
                authenticatedUserId,
                "CREATE_INSTALLMENT_APPLICATION",
                "INSTALLMENT_APPLICATION",
                applicationId,
                "Создана заявка на рассрочку."
        );

        return Response.success(
                request.getRequestId(),
                "Заявка на рассрочку успешно создана.",
                applicationId
        );
    }

    /**
     * Возвращает все заявки на рассрочку.
     */
    private Response processGetInstallmentApplications(
            Request request,
            User authenticatedUser
    ) {
        if (installmentService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис рассрочки недоступен."
            );
        }

        List<InstallmentApplication> applications =
                installmentService.findAllApplications();

        if (hasRole(authenticatedUser, RoleType.SALES_MANAGER)) {
            Long userId = authenticatedUser.getUserId();

            applications = applications.stream()
                    .filter(application ->
                            application.getSale() != null
                                    && application.getSale().getUser() != null
                                    && userId.equals(
                                    application.getSale().getUser().getUserId()
                            )
                    )
                    .toList();
        }

        return Response.success(
                request.getRequestId(),
                "Список заявок успешно получен.",
                (java.io.Serializable) new ArrayList<>(applications)
        );
    }

    private Response processGetInstallmentApplicationById(
            Request request,
            User authenticatedUser
    ) {
        if (installmentService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис рассрочки недоступен."
            );
        }

        if (!(request.getPayload() instanceof Long applicationId)
                || applicationId <= 0) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Некорректный идентификатор заявки."
            );
        }

        Optional<InstallmentApplication> optionalApplication =
                installmentService.findApplicationById(applicationId);

        if (optionalApplication.isEmpty()) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.NOT_FOUND,
                    "Заявка с указанным идентификатором не найдена."
            );
        }

        InstallmentApplication application = optionalApplication.get();

        if (!canAccessApplication(application, authenticatedUser)) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.ACCESS_DENIED,
                    "Нет доступа к указанной заявке."
            );
        }

        return Response.success(
                request.getRequestId(),
                "Заявка успешно найдена.",
                application
        );
    }

    /**
     * Рассматривает заявку от имени авторизованного специалиста.
     */
    private Response processReviewApplication(
            Request request,
            Long authenticatedUserId
    ) {
        if (installmentService == null || userDao == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис рассрочки недоступен."
            );
        }

        if (!(request.getPayload() instanceof ReviewApplicationData data)) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Переданы некорректные данные рассмотрения заявки."
            );
        }

        User reviewer = getAuthenticatedUser(authenticatedUserId);

        InstallmentApplication application =
                installmentService.reviewApplication(
                        data.applicationId(),
                        data.decisionStatus(),
                        data.decisionReason(),
                        reviewer
                );

        publishAuditEvent(
                authenticatedUserId,
                "REVIEW_APPLICATION",
                "INSTALLMENT_APPLICATION",
                data.applicationId(),
                "Сохранено решение по заявке на рассрочку."
        );

        return Response.success(
                request.getRequestId(),
                "Решение по заявке успешно сохранено.",
                application
        );
    }


    /**
     * Возвращает график платежей по заявке.
     */
    private Response processGetPaymentSchedule(
            Request request,
            User authenticatedUser
    ) {
        if (installmentService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис рассрочки недоступен."
            );
        }

        if (!(request.getPayload() instanceof Long applicationId)
                || applicationId <= 0) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Некорректный идентификатор заявки."
            );
        }

        Optional<InstallmentApplication> optionalApplication =
                installmentService.findApplicationById(applicationId);

        if (optionalApplication.isEmpty()) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.NOT_FOUND,
                    "Заявка не найдена."
            );
        }

        if (!canAccessApplication(
                optionalApplication.get(),
                authenticatedUser
        )) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.ACCESS_DENIED,
                    "Нет доступа к графику платежей."
            );
        }

        List<PaymentScheduleItem> schedule =
                installmentService.getPaymentSchedule(applicationId);

        return Response.success(
                request.getRequestId(),
                "График платежей успешно получен.",
                (java.io.Serializable) new ArrayList<>(schedule)
        );
    }

    /**
     * Регистрирует платёж от имени авторизованного сотрудника.
     */
    private Response processRegisterPayment(
            Request request,
            Long authenticatedUserId
    ) {
        if (paymentService == null
                || saleService == null
                || installmentService == null
                || userDao == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис регистрации платежей недоступен."
            );
        }

        if (!(request.getPayload() instanceof RegisterPaymentData data)) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Переданы некорректные данные платежа."
            );
        }

        User operator = getAuthenticatedUser(authenticatedUserId);

        Sale sale = saleService.findById(data.saleId())
                .orElseThrow(() -> new ValidationException(
                        "Продажа не найдена."
                ));
        if (!canAccessSale(sale, operator)) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.ACCESS_DENIED,
                    "Нельзя регистрировать платежи по чужой продаже."
            );
        }
        Payment payment;

        if (data.paymentPurpose() == PaymentPurpose.INSTALLMENT_PAYMENT) {
            InstallmentApplication application =
                    installmentService.findApplicationById(
                            data.applicationId()
                    ).orElseThrow(() -> new ValidationException(
                            "Заявка на рассрочку не найдена."
                    ));
            if (application.getSale() == null
                    || !sale.getSaleId().equals(
                    application.getSale().getSaleId()
            )
                    || !canAccessApplication(application, operator)) {
                return Response.error(
                        request.getRequestId(),
                        ErrorCode.ACCESS_DENIED,
                        "Заявка не относится к доступной продаже."
                );
            }
            payment = new Payment(
                    null,
                    sale,
                    application,
                    data.paymentNumber(),
                    data.paymentDate(),
                    data.amount(),
                    data.paymentMethod(),
                    data.paymentPurpose(),
                    data.referenceNumber()
            );

            paymentService.registerPayment(payment, operator);

        } else {
            payment = new Payment(
                    null,
                    sale,
                    null,
                    null,
                    data.paymentDate(),
                    data.amount(),
                    data.paymentMethod(),
                    data.paymentPurpose(),
                    data.referenceNumber()
            );

            if (data.paymentPurpose() == PaymentPurpose.DOWN_PAYMENT) {
                paymentService.registerPayment(
                        payment,
                        operator,
                        data.applicationId()
                );
            } else {
                paymentService.registerPayment(payment, operator);
            }
        }

        publishAuditEvent(
                authenticatedUserId,
                "REGISTER_PAYMENT",
                "PAYMENT",
                payment.getPaymentId(),
                "Зарегистрирован платёж по продаже."
        );

        return Response.success(
                request.getRequestId(),
                "Платёж успешно зарегистрирован.",
                payment
        );
    }

    /**
     * Возвращает все платежи либо платежи конкретной продажи/заявки.
     */
    private Response processGetPayments(
            Request request,
            User authenticatedUser
    ) {
        if (paymentService == null
                || saleService == null
                || installmentService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис платежей недоступен."
            );
        }

        Object payload = request.getPayload();
        List<Payment> payments = new ArrayList<>();

        if (payload == null) {
            for (Sale sale : findAccessibleSales(authenticatedUser)) {
                payments.addAll(
                        paymentService.findPaymentsBySaleId(sale.getSaleId())
                );
            }

        } else if (payload instanceof GetPaymentsData data) {

            if (data.saleId() != null) {
                Optional<Sale> optionalSale =
                        saleService.findById(data.saleId());

                if (optionalSale.isEmpty()) {
                    return Response.error(
                            request.getRequestId(),
                            ErrorCode.NOT_FOUND,
                            "Продажа не найдена."
                    );
                }

                Sale sale = optionalSale.get();

                if (!canAccessSale(sale, authenticatedUser)) {
                    return Response.error(
                            request.getRequestId(),
                            ErrorCode.ACCESS_DENIED,
                            "Нет доступа к платежам этой продажи."
                    );
                }

                payments = paymentService.findPaymentsBySaleId(data.saleId());

            } else if (data.applicationId() != null) {
                Optional<InstallmentApplication> optionalApplication =
                        installmentService.findApplicationById(
                                data.applicationId()
                        );

                if (optionalApplication.isEmpty()) {
                    return Response.error(
                            request.getRequestId(),
                            ErrorCode.NOT_FOUND,
                            "Заявка не найдена."
                    );
                }

                InstallmentApplication application =
                        optionalApplication.get();

                if (!canAccessApplication(application, authenticatedUser)) {
                    return Response.error(
                            request.getRequestId(),
                            ErrorCode.ACCESS_DENIED,
                            "Нет доступа к платежам этой заявки."
                    );
                }

                payments = paymentService.findPaymentsBySaleId(
                        application.getSale().getSaleId()
                );

            } else {
                for (Sale sale : findAccessibleSales(authenticatedUser)) {
                    payments.addAll(
                            paymentService.findPaymentsBySaleId(sale.getSaleId())
                    );
                }
            }

        } else {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Переданы некорректные параметры получения платежей."
            );
        }

        return Response.success(
                request.getRequestId(),
                "Список платежей успешно получен.",
                (java.io.Serializable) new ArrayList<>(payments)
        );
    }
    /**
     * Возвращает продажи, доступные сотруднику.
     *
     * Менеджер получает собственные продажи.
     * Специалист получает продажи, по которым существуют заявки.
     */
    private List<Sale> findAccessibleSales(User user) {
        if (user == null || saleService == null) {
            return List.of();
        }

        // Менеджер видит только собственные продажи.
        if (hasRole(user, RoleType.SALES_MANAGER)) {
            return saleService.findByUserId(user.getUserId());
        }

        // Специалист видит только продажи, по которым существуют заявки.
        if (hasRole(user, RoleType.INSTALLMENT_SPECIALIST)) {
            if (installmentService == null) {
                return List.of();
            }

            List<Sale> sales = new ArrayList<>();

            for (InstallmentApplication application
                    : installmentService.findAllApplications()) {

                Sale sale = application.getSale();

                if (sale == null || sale.getSaleId() == null) {
                    continue;
                }

                boolean alreadyAdded = sales.stream()
                        .anyMatch(existing ->
                                sale.getSaleId().equals(existing.getSaleId())
                        );

                if (!alreadyAdded) {
                    sales.add(sale);
                }
            }

            return sales;
        }

        return List.of();
    }

    /**
     * Проверяет доступ сотрудника к продаже.
     */
    private boolean canAccessSale(Sale sale, User user) {
        if (sale == null || sale.getSaleId() == null || user == null) {
            return false;
        }

        return findAccessibleSales(user).stream()
                .anyMatch(accessibleSale ->
                        sale.getSaleId().equals(accessibleSale.getSaleId())
                );
    }

    /**
     * Проверяет доступ сотрудника к заявке.
     */
    private boolean canAccessApplication(
            InstallmentApplication application,
            User user
    ) {
        if (application == null
                || application.getSale() == null
                || user == null) {
            return false;
        }

        return canAccessSale(application.getSale(), user);
    }
    /**
     * Получает сотрудника из базы по идентификатору серверной сессии.
     */
    private User getAuthenticatedUser(Long authenticatedUserId) {
        if (userDao == null || authenticatedUserId == null) {
            throw new AuthenticationException(
                    ErrorCode.AUTHENTICATION_REQUIRED,
                    "Не удалось определить авторизованного сотрудника."
            );
        }

        User user = userDao.findById(authenticatedUserId)
                .orElseThrow(() -> new AuthenticationException(
                        ErrorCode.AUTHENTICATION_REQUIRED,
                        "Авторизованный сотрудник не найден."
                ));

        if (!user.isActive()) {
            throw new AuthenticationException(
                    ErrorCode.AUTHENTICATION_REQUIRED,
                    "Учётная запись сотрудника заблокирована."
            );
        }

        return user;
    }

    /**
     * Проверяет наличие одной из разрешённых ролей.
     */
    private boolean hasRole(User user, RoleType... allowedRoles) {
        if (user == null
                || user.getRole() == null
                || user.getRole().getRoleType() == null) {
            return false;
        }

        for (RoleType allowedRole : allowedRoles) {
            if (user.getRole().getRoleType() == allowedRole) {
                return true;
            }
        }

        return false;
    }

    /**
     * Возвращает список активных товаров.
     *
     * @param request запрос клиента
     * @return ответ со списком товаров
     */

    private Response processGetProducts(Request request) {
        if (productDao == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис товаров недоступен."
            );
        }

        List<Product> products = productDao.findAllActive();

        return Response.success(
                request.getRequestId(),
                "Список товаров успешно получен.",
                (java.io.Serializable) new ArrayList<>(products)
        );
    }


    /**
     * Возвращает товар по его идентификатору.
     *
     * @param request запрос клиента
     * @return ответ с найденным товаром
     */

    private Response processGetProductById(Request request) {
        if (productDao == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис товаров недоступен."
            );
        }

        Object payload = request.getPayload();

        if (!(payload instanceof Long productId) || productId <= 0) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Передан некорректный идентификатор товара."
            );
        }

        return productDao.findById(productId)
                .map(product -> Response.success(
                        request.getRequestId(),
                        "Товар успешно найден.",
                        product
                ))
                .orElseGet(() -> Response.error(
                        request.getRequestId(),
                        ErrorCode.NOT_FOUND,
                        "Товар с указанным идентификатором не найден."
                ));
    }



    /**
     * Возвращает список покупателей.
     */
    private Response processGetCustomers(Request request) {
        if (customerDao == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис покупателей недоступен."
            );
        }

        List<Customer> customers = customerDao.findAll();

        return Response.success(
                request.getRequestId(),
                "Список покупателей успешно получен.",
                (java.io.Serializable) new ArrayList<>(customers)
        );
    }


    /**
     * Возвращает покупателя по идентификатору.
     */
    private Response processGetCustomerById(Request request) {
        if (customerDao == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис покупателей недоступен."
            );
        }

        Object payload = request.getPayload();

        if (!(payload instanceof Long customerId) || customerId <= 0) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Передан некорректный идентификатор покупателя."
            );
        }

        return customerDao.findById(customerId)
                .map(customer -> Response.success(
                        request.getRequestId(),
                        "Покупатель успешно найден.",
                        customer
                ))
                .orElseGet(() -> Response.error(
                        request.getRequestId(),
                        ErrorCode.NOT_FOUND,
                        "Покупатель с указанным идентификатором не найден."
                ));
    }

    /**
     * Создаёт нового покупателя.
     */
    private Response processCreateCustomer(
            Request request,
            Long authenticatedUserId
    ) {
        if (customerService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис покупателей недоступен."
            );
        }

        Object payload = request.getPayload();

        if (!(payload instanceof CreateCustomerData data)) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Переданы некорректные данные покупателя."
            );
        }

        Customer customer = customerService.createCustomer(data);
        publishAuditEvent(
                authenticatedUserId,
                "CREATE_CUSTOMER",
                "CUSTOMER",
                customer.getCustomerId(),
                "Создан новый покупатель."
        );

        return Response.success(
                request.getRequestId(),
                "Покупатель успешно создан.",
                customer
        );
    }

    /**
     * Обновляет данные существующего покупателя.
     */
    private Response processUpdateCustomer(
            Request request,
            Long authenticatedUserId
    ){
        if (customerService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис покупателей недоступен."
            );
        }

        Object payload = request.getPayload();

        if (!(payload instanceof UpdateCustomerData data)) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Переданы некорректные данные покупателя."
            );
        }

        Customer customer = customerService.updateCustomer(data);
        publishAuditEvent(
                authenticatedUserId,
                "UPDATE_CUSTOMER",
                "CUSTOMER",
                customer.getCustomerId(),
                "Обновлены данные покупателя."
        );

        return Response.success(
                request.getRequestId(),
                "Данные покупателя успешно обновлены.",
                customer
        );
    }

    /**
     * Создаёт товар.
     */
    private Response processCreateProduct(
            Request request,
            Long authenticatedUserId
    ) {
        if (productService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис товаров недоступен."
            );
        }

        if (!(request.getPayload() instanceof CreateProductData data)) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Переданы некорректные данные товара."
            );
        }

        Product product = productService.createProduct(data);
        publishAuditEvent(
                authenticatedUserId,
                "CREATE_PRODUCT",
                "PRODUCT",
                product.getProductId(),
                "Создан новый товар."
        );

        return Response.success(
                request.getRequestId(),
                "Товар успешно создан.",
                product
        );
    }

    /**
     * Обновляет товар.
     */
    private Response processUpdateProduct(
            Request request,
            Long authenticatedUserId
    ) {
        if (productService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис товаров недоступен."
            );
        }

        if (!(request.getPayload() instanceof UpdateProductData data)) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Переданы некорректные данные товара."
            );
        }

        Product product = productService.updateProduct(data);
        publishAuditEvent(
                authenticatedUserId,
                "UPDATE_PRODUCT",
                "PRODUCT",
                product.getProductId(),
                "Обновлены данные товара."
        );
        return Response.success(
                request.getRequestId(),
                "Данные товара успешно обновлены.",
                product
        );
    }

    /**
     * Деактивирует товар по идентификатору.
     */
    private Response processDeactivateProduct(
            Request request,
            Long authenticatedUserId
    ){
        if (productService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис товаров недоступен."
            );
        }

        if (!(request.getPayload() instanceof Long productId)
                || productId <= 0) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Передан некорректный идентификатор товара."
            );
        }

        boolean deactivated = productService.deactivateProduct(productId);
        if (deactivated) {
            publishAuditEvent(
                    authenticatedUserId,
                    "DEACTIVATE_PRODUCT",
                    "PRODUCT",
                    productId,
                    "Товар деактивирован."
            );
        }

        return Response.success(
                request.getRequestId(),
                deactivated
                        ? "Товар успешно деактивирован."
                        : "Товар уже деактивирован.",
                deactivated
        );
    }

    /**
     * Возвращает список категорий.
     */
    private Response processGetCategories(Request request) {
        if (categoryService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис категорий недоступен."
            );
        }

        return Response.success(
                request.getRequestId(),
                "Список категорий успешно получен.",
                (java.io.Serializable) new ArrayList<>(categoryService.findAll())
        );
    }

    /**
     * Создаёт категорию.
     */
    private Response processCreateCategory(
            Request request,
            Long authenticatedUserId
    ) {
        if (categoryService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис категорий недоступен."
            );
        }

        if (!(request.getPayload() instanceof CreateCategoryData data)) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Переданы некорректные данные категории."
            );
        }

        Category category = categoryService.createCategory(data);
        publishAuditEvent(
                authenticatedUserId,
                "CREATE_CATEGORY",
                "CATEGORY",
                category.getCategoryId(),
                "Создана новая категория."
        );

        return Response.success(
                request.getRequestId(),
                "Категория успешно создана.",
                category
        );
    }

    /**
     * Обновляет категорию.
     */
    private Response processUpdateCategory(
            Request request,
            Long authenticatedUserId
    ) {
        if (categoryService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис категорий недоступен."
            );
        }

        if (!(request.getPayload() instanceof UpdateCategoryData data)) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Переданы некорректные данные категории."
            );
        }

        Category category = categoryService.updateCategory(data);
        publishAuditEvent(
                authenticatedUserId,
                "UPDATE_CATEGORY",
                "CATEGORY",
                category.getCategoryId(),
                "Обновлены данные категории."
        );
        return Response.success(
                request.getRequestId(),
                "Данные категории успешно обновлены.",
                category
        );
    }
    /**
     * Формирует отчёт по переданным параметрам.
     */
    private Response processGenerateReport(
            Request request,
            User authenticatedUser
    ) {
        if (reportService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис формирования отчётов недоступен."
            );
        }

        if (!(request.getPayload() instanceof ReportRequestData data)) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Переданы некорректные параметры отчёта."
            );
        }

        List<ReportRow> rows = reportService.generateReport(
                data,
                authenticatedUser
        );

        return Response.success(
                request.getRequestId(),
                "Отчёт успешно сформирован.",
                (java.io.Serializable) new ArrayList<>(rows)
        );
    }
    /**
     * Возвращает полный журнал аудита.
     *
     * Доступ к запросу разрешается только администратору
     * согласно AccessPolicy.
     */
    private Response processGetAuditLog(Request request) {
        if (auditService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис аудита недоступен."
            );
        }

        List<AuditEvent> events = auditService.findAll();

        return Response.success(
                request.getRequestId(),
                "Журнал аудита успешно получен.",
                (java.io.Serializable) new ArrayList<>(events)
        );
    }

    /**
     * Возвращает список пользователей.
     */
    private Response processGetUsers(Request request) {
        if (userService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис пользователей недоступен."
            );
        }

        List<User> users = userService.findAll();

        return Response.success(
                request.getRequestId(),
                "Список пользователей успешно получен.",
                (java.io.Serializable) new ArrayList<>(users)
        );
    }

    /**
     * Возвращает пользователя по идентификатору.
     */
    private Response processGetUserById(Request request) {
        if (userService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис пользователей недоступен."
            );
        }

        if (!(request.getPayload() instanceof Long userId)
                || userId <= 0) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Передан некорректный идентификатор пользователя."
            );
        }

        User user = userService.findById(userId);

        return Response.success(
                request.getRequestId(),
                "Пользователь успешно найден.",
                user
        );
    }

    /**
     * Создаёт пользователя.
     */
    private Response processCreateUser(
            Request request,
            Long authenticatedUserId
    ) {
        if (userService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис пользователей недоступен."
            );
        }

        if (!(request.getPayload() instanceof CreateUserData data)) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Переданы некорректные данные пользователя."
            );
        }

        User user = userService.createUser(data);

        publishAuditEvent(
                authenticatedUserId,
                "CREATE_USER",
                "USER",
                user.getUserId(),
                "Создана учётная запись пользователя."
        );

        return Response.success(
                request.getRequestId(),
                "Пользователь успешно создан.",
                user
        );
    }

    /**
     * Обновляет данные пользователя.
     */
    private Response processUpdateUser(
            Request request,
            Long authenticatedUserId
    ) {
        if (userService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис пользователей недоступен."
            );
        }

        if (!(request.getPayload() instanceof UpdateUserData data)) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Переданы некорректные данные пользователя."
            );
        }

        User user = userService.updateUser(data);

        publishAuditEvent(
                authenticatedUserId,
                "UPDATE_USER",
                "USER",
                user.getUserId(),
                "Обновлены данные учётной записи пользователя."
        );

        return Response.success(
                request.getRequestId(),
                "Данные пользователя успешно обновлены.",
                user
        );
    }

    /**
     * Блокирует пользователя и завершает его активные сессии.
     */
    private Response processBlockUser(
            Request request,
            Long authenticatedUserId
    ) {
        if (userService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис пользователей недоступен."
            );
        }

        if (!(request.getPayload() instanceof Long userId)
                || userId <= 0) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Передан некорректный идентификатор пользователя."
            );
        }
        if (userId.equals(authenticatedUserId)) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.BUSINESS_RULE,
                    "Нельзя заблокировать собственную учётную запись."
            );
        }
        User user = userService.blockUser(userId);

        publishAuditEvent(
                authenticatedUserId,
                "BLOCK_USER",
                "USER",
                user.getUserId(),
                "Заблокирована учётная запись пользователя."
        );

        return Response.success(
                request.getRequestId(),
                "Пользователь успешно заблокирован.",
                user
        );
    }
}

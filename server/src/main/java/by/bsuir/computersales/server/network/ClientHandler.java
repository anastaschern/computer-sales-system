
package by.bsuir.computersales.server.network;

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
import by.bsuir.computersales.server.exception.BusinessRuleException;
import by.bsuir.computersales.server.exception.ValidationException;

import java.math.BigDecimal;
import java.math.BigInteger;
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
import java.util.Objects;

/**
 * Обрабатывает соединение с одним клиентом.
 *
 * Каждый экземпляр ClientHandler выполняется
 * в отдельном потоке серверного пула.
 */
public class ClientHandler implements Runnable {

    private static final long MAX_DEPTH = 20;
    private static final long MAX_REFERENCES = 1_000;
    private static final long MAX_BYTES = 1_048_576;
    private static final long MAX_ARRAY_LENGTH = 10_000;

    private final Socket clientSocket;
    private final AuthService authService;
    private final ProductDao productDao;
    private final UserDao userDao;
    private final SaleService saleService;
    private final InstallmentService installmentService;
    private final PaymentService paymentService;

    private volatile boolean running = true;

    public ClientHandler(Socket clientSocket) {
        this(clientSocket, null, null, null, null, null, null);
    }

    public ClientHandler(
            Socket clientSocket,
            AuthService authService
    ) {
        this(clientSocket, authService, null, null, null, null, null);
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
                null,
                null,
                null,
                null
        );
    }

    public ClientHandler(
            Socket clientSocket,
            AuthService authService,
            ProductDao productDao,
            UserDao userDao,
            SaleService saleService,
            InstallmentService installmentService,
            PaymentService paymentService
    ) {
        if (clientSocket == null) {
            throw new IllegalArgumentException(
                    "Сокет клиента не должен быть null"
            );
        }

        this.clientSocket = clientSocket;
        this.authService = authService;
        this.productDao = productDao;
        this.userDao = userDao;
        this.saleService = saleService;
        this.installmentService = installmentService;
        this.paymentService = paymentService;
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

            System.out.println(
                    "Начата обработка клиента: "
                            + socket.getRemoteSocketAddress()
            );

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
            System.err.println(
                    "Отклонён недопустимый объект от клиента: "
                            + e.getMessage()
            );
        } catch (IOException e) {
            System.err.println(
                    "Ошибка соединения с клиентом: "
                            + e.getMessage()
            );
        } catch (ClassNotFoundException e) {
            System.err.println(
                    "Получен неизвестный класс объекта."
            );
        } finally {
            running = false;

            System.out.println(
                    "Соединение с клиентом закрыто."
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
                    || serialClass == String.class
                    || serialClass == java.util.UUID.class
                    || serialClass == Enum.class
                    || serialClass.isEnum()

                    || serialClass == LoginRequestData.class
                    || serialClass == CreateUserData.class
                    || serialClass == CreateSaleData.class
                    || serialClass == SaleItemData.class
                    || serialClass == CreateInstallmentApplicationData.class
                    || serialClass == ReviewApplicationData.class
                    || serialClass == RegisterPaymentData.class
                    || serialClass == GetPaymentsData.class

                    || serialClass == PaymentType.class
                    || serialClass == PaymentMethod.class
                    || serialClass == PaymentPurpose.class
                    || serialClass == InstallmentApplicationStatus.class

                    || serialClass == Long.class
                    || serialClass == Number.class
                    || serialClass == BigDecimal.class
                    || serialClass == BigInteger.class
                    || serialClass == byte[].class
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

        authService.getAuthenticatedUserId(sessionToken);
        authService.logout(sessionToken);

        return Response.success(
                request.getRequestId(),
                "Сеанс пользователя завершён.",
                null
        );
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

        return switch (request.getType()) {
            case GET_PRODUCTS -> processGetProducts(request);
            case GET_PRODUCT_BY_ID -> processGetProductById(request);

            case GET_SALES -> processGetSales(request);
            case GET_SALE_BY_ID -> processGetSaleById(request);

            case CREATE_SALE -> processCreateSale(
                    request,
                    authenticatedUserId
            );

            case CREATE_INSTALLMENT_APPLICATION ->
                    processCreateInstallmentApplication(
                            request,
                            authenticatedUserId
                    );

            case GET_INSTALLMENT_APPLICATIONS ->
                    processGetInstallmentApplications(request);

            case GET_INSTALLMENT_APPLICATION_BY_ID ->
                    processGetInstallmentApplicationById(request);

            case REVIEW_APPLICATION ->
                    processReviewApplication(
                            request,
                            authenticatedUserId
                    );

            case GET_PAYMENT_SCHEDULE ->
                    processGetPaymentSchedule(request);

            case REGISTER_PAYMENT ->
                    processRegisterPayment(
                            request,
                            authenticatedUserId
                    );

            case GET_PAYMENTS ->
                    processGetPayments(request);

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
    private Response processGetSales(Request request) {
        if (saleService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис продаж недоступен."
            );
        }

        List<Sale> sales = saleService.findAll();

        return Response.success(
                request.getRequestId(),
                "Список продаж успешно получен.",
                (java.io.Serializable) new ArrayList<>(sales)
        );
    }

    /**
     * Возвращает продажу по идентификатору.
     */
    private Response processGetSaleById(Request request) {
        if (saleService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис продаж недоступен."
            );
        }

        Object payload = request.getPayload();

        if (!(payload instanceof Long saleId) || saleId <= 0) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.VALIDATION,
                    "Передан некорректный идентификатор продажи."
            );
        }

        return saleService.findById(saleId)
                .map(sale -> Response.success(
                        request.getRequestId(),
                        "Продажа успешно найдена.",
                        sale
                ))
                .orElseGet(() -> Response.error(
                        request.getRequestId(),
                        ErrorCode.BUSINESS_RULE,
                        "Продажа с указанным идентификатором не найдена."
                ));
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
        if (installmentService == null || userDao == null) {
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
                RoleType.ADMIN,
                RoleType.SALES_MANAGER
        )) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.ACCESS_DENIED,
                    "Недостаточно прав для создания заявки."
            );
        }

        Long applicationId = installmentService.createApplication(
                data.saleId(),
                data.termMonths(),
                data.downPaymentAmount()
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
            Request request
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

        return Response.success(
                request.getRequestId(),
                "Список заявок успешно получен.",
                (java.io.Serializable) new ArrayList<>(applications)
        );
    }

    /**
     * Возвращает заявку по идентификатору.
     */
    private Response processGetInstallmentApplicationById(
            Request request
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

        return installmentService.findApplicationById(applicationId)
                .map(application -> Response.success(
                        request.getRequestId(),
                        "Заявка успешно найдена.",
                        application
                ))
                .orElseGet(() -> Response.error(
                        request.getRequestId(),
                        ErrorCode.NOT_FOUND,
                        "Заявка с указанным идентификатором не найдена."
                ));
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

        return Response.success(
                request.getRequestId(),
                "Решение по заявке успешно сохранено.",
                application
        );
    }

    /**
     * Возвращает график платежей по заявке.
     */
    private Response processGetPaymentSchedule(Request request) {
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

        Payment payment;

        if (data.paymentPurpose() == PaymentPurpose.INSTALLMENT_PAYMENT) {
            InstallmentApplication application =
                    installmentService.findApplicationById(
                            data.applicationId()
                    ).orElseThrow(() -> new ValidationException(
                            "Заявка на рассрочку не найдена."
                    ));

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

        return Response.success(
                request.getRequestId(),
                "Платёж успешно зарегистрирован.",
                payment
        );
    }

    /**
     * Возвращает все платежи либо платежи конкретной продажи/заявки.
     */
    private Response processGetPayments(Request request) {
        if (paymentService == null) {
            return Response.error(
                    request.getRequestId(),
                    ErrorCode.INTERNAL,
                    "Сервис платежей недоступен."
            );
        }

        Object payload = request.getPayload();

        List<Payment> payments;

        if (payload == null) {
            payments = paymentService.findAllPayments();

        } else if (payload instanceof GetPaymentsData data) {

            if (data.saleId() != null) {
                payments = paymentService.findPaymentsBySaleId(
                        data.saleId()
                );

            } else if (data.applicationId() != null) {
                payments = paymentService.findPaymentsByApplicationId(
                        data.applicationId()
                );

            } else {
                payments = paymentService.findAllPayments();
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
}

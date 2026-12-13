
package by.bsuir.computersales.server.network;

import by.bsuir.computersales.server.config.ServerConfig;
import by.bsuir.computersales.server.dao.UserDaoImpl;
import by.bsuir.computersales.server.database.DatabaseManager;
import by.bsuir.computersales.server.security.PasswordHasher;
import by.bsuir.computersales.server.security.SessionManager;
import by.bsuir.computersales.server.service.AuthService;
import by.bsuir.computersales.server.dao.ProductDaoImpl;
import by.bsuir.computersales.server.dao.CategoryDao;
import by.bsuir.computersales.server.dao.CategoryDaoImpl;
import by.bsuir.computersales.server.factory.ProductFactory;
import by.bsuir.computersales.server.dao.ProductDao;
import by.bsuir.computersales.server.dao.UserDao;
import by.bsuir.computersales.server.dao.SaleDao;
import by.bsuir.computersales.server.dao.SaleDaoImpl;
import by.bsuir.computersales.server.dao.InstallmentApplicationDao;
import by.bsuir.computersales.server.dao.InstallmentApplicationDaoImpl;
import by.bsuir.computersales.server.dao.PaymentDao;
import by.bsuir.computersales.server.dao.PaymentDaoImpl;
import by.bsuir.computersales.server.dao.PaymentScheduleDao;
import by.bsuir.computersales.server.dao.PaymentScheduleDaoImpl;
import by.bsuir.computersales.server.service.SaleService;
import by.bsuir.computersales.server.service.InstallmentService;
import by.bsuir.computersales.server.service.PaymentService;
import by.bsuir.computersales.server.dao.CustomerDao;
import by.bsuir.computersales.server.dao.CustomerDaoImpl;
import by.bsuir.computersales.server.service.CustomerService;
import by.bsuir.computersales.server.service.ProductService;
import by.bsuir.computersales.server.service.CategoryService;
import by.bsuir.computersales.server.dao.RoleDao;
import by.bsuir.computersales.server.dao.RoleDaoImpl;
import by.bsuir.computersales.server.service.UserService;
import by.bsuir.computersales.server.dao.AuditDao;
import by.bsuir.computersales.server.dao.AuditDaoImpl;
import by.bsuir.computersales.server.service.AuditService;
import by.bsuir.computersales.server.service.ReportService;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Главный класс многопоточного сервера.
 *
 * Отвечает за загрузку конфигурации,
 * подключение к базе данных, авторизацию
 * пользователей и приём клиентских подключений.
 */
public class ServerMain {

    private static final Logger LOGGER =
            Logger.getLogger(ServerMain.class.getName());

    private final CustomerDao customerDao;
    private final ServerConfig config;
    private final DatabaseManager databaseManager;
    private final ExecutorService clientPool;
    private final AuthService authService;
    private final ProductDao productDao;
    private final CategoryDao categoryDao;
    private final ProductService productService;
    private final CategoryService categoryService;
    private final UserDao userDao;
    private final SaleService saleService;
    private final InstallmentService installmentService;
    private final PaymentService paymentService;
    private final CustomerService customerService;
    private final RoleDao roleDao;
    private final UserService userService;
    private final AuditService auditService;
    private final ReportService reportService;

    private ServerSocket serverSocket;
    private volatile boolean running;

    /**
     * Активные клиентские сокеты.
     *
     * Нужны для принудительного закрытия подключений
     * при остановке сервера.
     */
    private final Set<Socket> activeClientSockets =
            ConcurrentHashMap.newKeySet();

    /**
     * Создаёт сервер и необходимые компоненты приложения.
     *
     * @param config настройки сервера
     */
    public ServerMain(ServerConfig config) {
        if (config == null) {
            throw new IllegalArgumentException(
                    "Конфигурация сервера не должна быть null"
            );
        }

        this.config = config;

        // Создаём менеджер подключений к базе данных.
        this.databaseManager = new DatabaseManager(config);

        // DAO и сервис журнала аудита.
        AuditDao auditDao = new AuditDaoImpl(databaseManager);
        this.auditService = new AuditService(auditDao);

        // DAO пользователей.
        this.userDao = new UserDaoImpl(databaseManager);
// DAO ролей.
        this.roleDao = new RoleDaoImpl(databaseManager);
// DAO товаров.
        this.productDao = new ProductDaoImpl(databaseManager);
        this.categoryDao = new CategoryDaoImpl(databaseManager);
        this.productService = new ProductService(productDao, categoryDao, new ProductFactory());
        this.categoryService = new CategoryService(categoryDao);
// DAO покупателей.
        this.customerDao = new CustomerDaoImpl(databaseManager);
        this.customerService = new CustomerService(customerDao);
// DAO продаж.
        SaleDao saleDao = new SaleDaoImpl(databaseManager);

// DAO заявок на рассрочку.
        InstallmentApplicationDao applicationDao =
                new InstallmentApplicationDaoImpl(databaseManager);

// DAO платежей.
        PaymentDao paymentDao =
                new PaymentDaoImpl(databaseManager);

// DAO графика платежей.
        PaymentScheduleDao paymentScheduleDao =
                new PaymentScheduleDaoImpl(databaseManager);

// Сервис авторизации.
        PasswordHasher passwordHasher = new PasswordHasher();

        SessionManager sessionManager = new SessionManager(
                config.getSessionTimeoutSeconds()
        );

        this.authService = new AuthService(
                userDao,
                passwordHasher,
                sessionManager
        );
// Сервис управления пользователями.
        this.userService = new UserService(
                userDao,
                roleDao,
                passwordHasher,
                authService
        );

// Сервис продаж.
        this.saleService = new SaleService(saleDao);

// Сервис рассрочки.
        this.installmentService = new InstallmentService(
                applicationDao,
                paymentScheduleDao,
                paymentDao,
                saleDao,
                config,
                databaseManager
        );

        // Сервис формирования отчётов.
        this.reportService = new ReportService(
                saleService,
                productService,
                installmentService
        );

// Сервис платежей.
        this.paymentService = new PaymentService(
                paymentDao,
                paymentScheduleDao,
                applicationDao,
                saleDao,
                databaseManager
        );

// Пул потоков.
        this.clientPool = Executors.newFixedThreadPool(
                config.getThreadPoolSize()
        );
    }

    /**
     * Запускает сервер и начинает принимать подключения.
     */
    public void start() throws IOException {
        if (running) {
            throw new IllegalStateException(
                    "Сервер уже запущен"
            );
        }

        serverSocket = new ServerSocket();

        serverSocket.bind(new InetSocketAddress(
                config.getServerHost(),
                config.getServerPort()
        ));

        running = true;

        LOGGER.info(
                "Сервер запущен. Адрес: "
                        + config.getServerHost()
                        + ", порт: " + serverSocket.getLocalPort()
                        + ", размер пула потоков: "
                        + config.getThreadPoolSize()
        );

        try {
            while (running) {
                Socket clientSocket = serverSocket.accept();

                LOGGER.info(
                        "Подключился клиент: "
                                + clientSocket.getRemoteSocketAddress()
                );

                activeClientSockets.add(clientSocket);

                if (!running) {
                    activeClientSockets.remove(clientSocket);

                    try {
                        clientSocket.close();
                    } catch (IOException e) {
                        LOGGER.log(
                                Level.WARNING,
                                "Ошибка закрытия клиентского сокета",
                                e
                        );
                    }

                    break;
                }

                try {
                    clientPool.execute(() -> {
                        try {
                            new ClientHandler(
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
                                    reportService
                            ).run();

                        } finally {
                            activeClientSockets.remove(clientSocket);
                        }
                    });

                } catch (RejectedExecutionException e) {
                    activeClientSockets.remove(clientSocket);

                    try {
                        clientSocket.close();
                    } catch (IOException closeException) {
                        LOGGER.log(
                                Level.WARNING,
                                "Ошибка закрытия клиентского сокета",
                                closeException
                        );
                    }

                    if (running) {
                        throw e;
                    }
                }
            }

        } catch (IOException e) {
            if (running || serverSocket == null || !serverSocket.isClosed()) {
                LOGGER.log(
                        Level.SEVERE,
                        "Ошибка запуска или работы сервера",
                        e
                );
                throw e;
            }

        } finally {
            stop();
        }
    }

    /**
     * Возвращает фактический порт, на котором работает сервер.
     *
     * @return номер порта или -1, если сервер ещё не запущен
     */
    public int getLocalPort() {
        if (serverSocket == null || serverSocket.isClosed()) {
            return -1;
        }

        return serverSocket.getLocalPort();
    }

    /**
     * Останавливает сервер и освобождает ресурсы.
     */
    public void stop() {
        running = false;

        if (serverSocket != null && !serverSocket.isClosed()) {
            try {
                serverSocket.close();
            } catch (IOException e) {
                LOGGER.log(
                        Level.WARNING,
                        "Ошибка закрытия серверного сокета",
                        e
                );
            }
        }

        for (Socket clientSocket : activeClientSockets) {
            try {
                clientSocket.close();
            } catch (IOException e) {
                LOGGER.log(
                        Level.WARNING,
                        "Ошибка закрытия клиентского соединения",
                        e
                );
            }
        }

        clientPool.shutdown();

        try {
            if (!clientPool.awaitTermination(5, TimeUnit.SECONDS)) {
                clientPool.shutdownNow();
            }
        } catch (InterruptedException e) {
            LOGGER.log(
                    Level.WARNING,
                    "Ожидание завершения клиентских потоков прервано",
                    e
            );
            clientPool.shutdownNow();
            Thread.currentThread().interrupt();
        }

        databaseManager.close();

        LOGGER.info("Сервер остановлен.");
    }
    /**
     * Точка входа в приложение.
     *
     * Первый аргумент командной строки позволяет
     * указать путь к файлу конфигурации.
     */
    public static void main(String[] args) {
        Path configPath = args.length > 0
                ? Path.of(args[0])
                : Path.of("server.properties");

        try {
            ServerConfig config = ServerConfig.load(configPath);

            ServerMain server = new ServerMain(config);

            Runtime.getRuntime().addShutdownHook(
                    new Thread(server::stop)
            );

            server.start();

        } catch (Exception e) {
            LOGGER.log(
                    Level.SEVERE,
                    "Не удалось запустить сервер",
                    e
            );
        }
    }
}

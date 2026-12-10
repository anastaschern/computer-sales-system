
package by.bsuir.computersales.server.network;

import by.bsuir.computersales.server.config.ServerConfig;
import by.bsuir.computersales.server.dao.UserDaoImpl;
import by.bsuir.computersales.server.database.DatabaseManager;
import by.bsuir.computersales.server.security.PasswordHasher;
import by.bsuir.computersales.server.security.SessionManager;
import by.bsuir.computersales.server.service.AuthService;
import by.bsuir.computersales.server.dao.ProductDaoImpl;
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

/**
 * Главный класс многопоточного сервера.
 *
 * Отвечает за загрузку конфигурации,
 * подключение к базе данных, авторизацию
 * пользователей и приём клиентских подключений.
 */
public class ServerMain {

    private final CustomerDao customerDao;
    private final ServerConfig config;
    private final DatabaseManager databaseManager;
    private final ExecutorService clientPool;
    private final AuthService authService;
    private final ProductDao productDao;
    private final UserDao userDao;
    private final SaleService saleService;
    private final InstallmentService installmentService;
    private final PaymentService paymentService;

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

        // DAO пользователей.
        this.userDao = new UserDaoImpl(databaseManager);

// DAO товаров.
        this.productDao = new ProductDaoImpl(databaseManager);
// DAO покупателей.
        this.customerDao = new CustomerDaoImpl(databaseManager);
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

        System.out.println("Сервер запущен.");
        System.out.println(
                "Адрес: " + config.getServerHost()
        );
        System.out.println(
                "Порт: " + config.getServerPort()
        );
        System.out.println(
                "Размер пула потоков: "
                        + config.getThreadPoolSize()
        );

        try {
            while (running) {
                Socket clientSocket = serverSocket.accept();

                System.out.println(
                        "Подключился клиент: "
                                + clientSocket.getRemoteSocketAddress()
                );

// Регистрируем подключение.
                activeClientSockets.add(clientSocket);

// Если сервер уже останавливается,
// закрываем новое подключение.
                if (!running) {
                    activeClientSockets.remove(clientSocket);

                    try {
                        clientSocket.close();
                    } catch (IOException e) {
                        System.err.println(
                                "Ошибка закрытия клиентского сокета: "
                                        + e.getMessage()
                        );
                    }

                    break;
                }

                try {
                    // Каждый клиент обрабатывается в отдельном потоке.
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
                                    paymentService
                            ).run();

                        } finally {
                            // Удаляем подключение после завершения обработки.
                            activeClientSockets.remove(clientSocket);
                        }
                    });

                } catch (RejectedExecutionException e) {
                    activeClientSockets.remove(clientSocket);

                    try {
                        clientSocket.close();
                    } catch (IOException closeException) {
                        System.err.println(
                                "Ошибка закрытия клиентского сокета: "
                                        + closeException.getMessage()
                        );
                    }

                    // При штатной остановке отказ пула ожидаем.
                    // В остальных случаях передаём ошибку дальше.
                    if (running) {
                        throw e;
                    }
                }
            }

        } catch (IOException e) {
            // Ошибка запуска или неожиданная ошибка работы сервера
            // должна передаваться вызывающему коду.
            // Исключение при закрытии сокета во время штатной остановки
            // не считается ошибкой.
            if (running || serverSocket == null || !serverSocket.isClosed()) {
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
                System.err.println(
                        "Ошибка закрытия серверного сокета: "
                                + e.getMessage()
                );
            }
        }
        // Закрываем все активные клиентские соединения.
        // Это разблокирует ClientHandler, ожидающие запросы
        // от клиентов в readObject().
        for (Socket clientSocket : activeClientSockets) {
            try {
                clientSocket.close();
            } catch (IOException e) {
                System.err.println(
                        "Ошибка закрытия клиентского соединения: "
                                + e.getMessage()
                );
            }
        }

        clientPool.shutdown();

        try {
            if (!clientPool.awaitTermination(5, TimeUnit.SECONDS)) {
                clientPool.shutdownNow();
            }
        } catch (InterruptedException e) {
            clientPool.shutdownNow();
            Thread.currentThread().interrupt();
        }

        databaseManager.close();

        System.out.println("Сервер остановлен.");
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
            System.err.println(
                    "Не удалось запустить сервер: "
                            + e.getMessage()
            );

            e.printStackTrace();
        }
    }
}

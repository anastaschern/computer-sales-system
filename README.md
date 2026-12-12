# Система учёта продаж компьютерной техники и оплаты в рассрочку

Клиент-серверное программное средство для учёта продаж компьютерной техники, покупателей, платежей и заявок на оформление рассрочки.

## 1. Технологии

- Java 25
- Maven
- JavaFX 25.0.1
- PostgreSQL 14 и выше (разработка выполнялась с PostgreSQL 18)
- PostgreSQL JDBC 42.7.14
- HikariCP 7.1.0
- SLF4J 2.0.17
- JUnit 6.0.0

## 2. Структура проекта

Проект состоит из трёх Maven-модулей:

- `common` — общие модели, перечисления и классы протокола взаимодействия клиента и сервера.
- `server` — серверная часть, обработка запросов, бизнес-логика, работа с базой данных и проверки прав доступа.
- `client` — графический клиент на JavaFX.

Дополнительные файлы и каталоги:

- `database/` — SQL-скрипты создания схемы и наполнения базы данных.
- `server.properties.example` — пример конфигурации сервера.
- `server.properties` — локальная конфигурация рабочего сервера.
- `server-test.properties` — локальная конфигурация тестовой базы данных.

## 3. Подготовка базы данных

Для работы приложения необходим PostgreSQL.

Создайте рабочую базу данных:

```sql
CREATE DATABASE installment_shop;
```

Для выполнения интеграционных тестов создайте отдельную базу:

```sql
CREATE DATABASE installment_shop_test;
```

### 3.1. Создание рабочей базы

Выполните SQL-скрипты из корневого каталога проекта в следующем порядке:

1. `database/schema.sql` — создание таблиц и ограничений.
2. `database/seed.sql` — добавление обязательных справочных данных.
3. `database/test-data.sql` — необязательное добавление демонстрационных данных для разработки и проверки приложения.

Пример выполнения в PowerShell:

```powershell
psql -U postgres -d installment_shop -f database/schema.sql
psql -U postgres -d installment_shop -f database/seed.sql
psql -U postgres -d installment_shop -f database/test-data.sql
```

Файл `test-data.sql` предназначен для разработки и демонстрации. Не используйте его как обязательный набор данных рабочей системы.

### 3.2. Подготовка тестовой базы

Для тестовой базы выполните:

```powershell
psql -U postgres -d installment_shop_test -f database/schema.sql
psql -U postgres -d installment_shop_test -f database/seed.sql
psql -U postgres -d installment_shop_test -f database/test-fixtures.sql
```

Файл `test-fixtures.sql` содержит фиксированные данные, используемые интеграционными тестами. Он предназначен для однократного выполнения после создания схемы и справочных данных.

Не запускайте `test-fixtures.sql` повторно без предварительной подготовки базы.

### 3.3. Удаление схемы

Файл `database/drop-schema.sql` удаляет таблицы базы данных.

Используйте его только в отдельной базе разработки или тестирования, когда требуется пересоздать схему. Не выполняйте этот скрипт на рабочей базе с пользовательскими данными.

## 4. Настройка сервера

В корневом каталоге проекта находится пример конфигурации:

`server.properties.example`

Создайте локальный файл конфигурации:

```powershell
Copy-Item server.properties.example server.properties
```

Откройте `server.properties` и укажите параметры подключения к PostgreSQL:

```properties
server.host=127.0.0.1
server.port=8080

server.thread-pool-size=20
server.session-timeout-seconds=1800

database.url=jdbc:postgresql://localhost:5432/installment_shop
database.username=postgres
database.password=YOUR_PASSWORD
database.pool-size=10

rules.term.min=3
rules.term.max=24
rules.down_payment.min_percent=10
rules.financed.max=10000.00
rules.active.max=2
```

Замените `YOUR_PASSWORD` на пароль пользователя PostgreSQL.

Основные параметры:

- `server.host` — адрес сервера.
- `server.port` — порт сервера.
- `server.thread-pool-size` — размер пула потоков обработки клиентских подключений.
- `server.session-timeout-seconds` — время бездействия пользовательской сессии.
- `database.url` — JDBC URL базы данных.
- `database.username` и `database.password` — учётные данные PostgreSQL.
- `database.pool-size` — размер пула соединений с базой данных.
- `rules.*` — параметры правил оформления рассрочки.

Не добавляйте локальные файлы с паролями в Git.

### 4.1. Конфигурация тестирования

Для интеграционных тестов используется отдельный файл `server-test.properties`.

Он должен содержать параметры подключения к `installment_shop_test`, а также необходимые параметры сервера и правил рассрочки.

Тестовая конфигурация не должна указывать на рабочую базу данных.

В каталоге `server/src/test/resources/` находится `server-unit-test.properties`. Он используется модульными тестами, которым требуется загрузить настройки сервера без подключения к реальной базе данных.

## 5. Сборка проекта

Для сборки требуются установленный JDK 25 и Maven.

Из корневого каталога проекта выполните:

```powershell
mvn clean package
```

Команда собирает все модули проекта.

Если Maven не добавлен в `PATH`, можно использовать Maven, встроенный в IntelliJ IDEA.

## 6. Запуск приложения

### 6.1. Запуск сервера

Сначала соберите сервер и его зависимости:

```powershell
mvn -pl server -am package
```

Затем из корневого каталога проекта запустите сервер:

```powershell
java -cp "server/target/classes;common/target/classes;server/target/dependency/*" by.bsuir.computersales.server.network.ServerMain server.properties
```

Сервер загружает настройки из указанного файла конфигурации.

Для корректной работы сервера PostgreSQL должен быть запущен, а рабочая база данных — подготовлена.

### 6.2. Запуск клиента

В отдельном окне PowerShell выполните:

```powershell
mvn -pl client org.openjfx:javafx-maven-plugin:0.0.8:run
```

После запуска откроется графическое приложение JavaFX.

Клиент должен подключаться к серверу, параметры которого соответствуют настройкам приложения.

## 7. Тестирование

Для запуска тестов серверного модуля выполните из корневого каталога проекта:

```powershell
mvn -pl server -am test
```

Для сборки без запуска тестов:

```powershell
mvn -pl server -am -DskipTests package
```

Тесты включают модульные и интеграционные проверки.

Интеграционные тесты используют отдельную базу данных `installment_shop_test` и файл конфигурации `server-test.properties`.

Перед их выполнением необходимо:

1. Создать базу данных `installment_shop_test`.
2. Выполнить скрипты `database/schema.sql` и `database/seed.sql`.
3. Выполнить `database/test-fixtures.sql`.
4. Настроить подключение к тестовой базе данных в `server-test.properties`.

Если файл `server-test.properties` отсутствует или тестовая база данных недоступна, интеграционные тесты автоматически пропускаются. Модульные тесты при этом продолжают выполняться.

Вспомогательный файл `server/src/test/resources/server-unit-test.properties` используется отдельными модульными тестами и не предназначен для подключения к реальной базе данных.
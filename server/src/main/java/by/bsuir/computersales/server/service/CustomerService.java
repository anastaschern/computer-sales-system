
package by.bsuir.computersales.server.service;

import by.bsuir.computersales.common.dto.CreateCustomerData;
import by.bsuir.computersales.common.dto.UpdateCustomerData;
import by.bsuir.computersales.common.model.Customer;
import by.bsuir.computersales.server.dao.CustomerDao;
import by.bsuir.computersales.server.exception.NotFoundException;
import by.bsuir.computersales.server.exception.ValidationException;

import java.util.List;
import java.util.Objects;

/**
 * Сервис управления покупателями.
 *
 * Выполняет проверку входных данных и координирует
 * операции доступа к данным покупателей.
 */
public class CustomerService {

    private static final int MAX_NAME_LENGTH = 200;
    private static final int MAX_PHONE_LENGTH = 30;
    private static final int MAX_EMAIL_LENGTH = 100;
    private static final int MAX_DOCUMENT_LENGTH = 255;

    private final CustomerDao customerDao;

    public CustomerService(CustomerDao customerDao) {
        this.customerDao = Objects.requireNonNull(
                customerDao,
                "DAO покупателей не должен быть null"
        );
    }

    /**
     * Возвращает список покупателей.
     */
    public List<Customer> findAll() {
        return customerDao.findAll();
    }

    /**
     * Возвращает покупателя по идентификатору.
     */
    public Customer findById(Long customerId) {
        validateId(customerId);

        return customerDao.findById(customerId)
                .orElseThrow(() -> new NotFoundException(
                        "Покупатель с идентификатором "
                                + customerId + " не найден"
                ));
    }

    /**
     * Регистрирует нового покупателя.
     */
    public Customer createCustomer(CreateCustomerData data) {
        if (data == null) {
            throw new ValidationException(
                    "Данные покупателя не должны быть null"
            );
        }

        Customer customer = new Customer(
                null,
                validateFullName(data.fullName()),
                validatePhone(data.phone()),
                validateOptional(data.email(), MAX_EMAIL_LENGTH, "Email"),
                validateOptional(
                        data.documentReference(),
                        MAX_DOCUMENT_LENGTH,
                        "Документ"
                )
        );

        Long customerId = customerDao.create(customer);
        customer.setCustomerId(customerId);

        return customer;
    }

    /**
     * Изменяет сведения о существующем покупателе.
     */
    public Customer updateCustomer(UpdateCustomerData data) {
        if (data == null) {
            throw new ValidationException(
                    "Данные покупателя не должны быть null"
            );
        }

        validateId(data.customerId());

        Customer customer = new Customer(
                data.customerId(),
                validateFullName(data.fullName()),
                validatePhone(data.phone()),
                validateOptional(data.email(), MAX_EMAIL_LENGTH, "Email"),
                validateOptional(
                        data.documentReference(),
                        MAX_DOCUMENT_LENGTH,
                        "Документ"
                )
        );

        if (!customerDao.update(customer)) {
            throw new NotFoundException(
                    "Покупатель с идентификатором "
                            + data.customerId() + " не найден"
            );
        }

        return customer;
    }

    private void validateId(Long customerId) {
        if (customerId == null || customerId <= 0) {
            throw new ValidationException(
                    "Идентификатор покупателя должен быть положительным"
            );
        }
    }

    private String validateFullName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            throw new ValidationException(
                    "ФИО покупателя обязательно для заполнения"
            );
        }

        String value = fullName.trim();

        if (value.length() > MAX_NAME_LENGTH) {
            throw new ValidationException(
                    "ФИО не должно превышать 200 символов"
            );
        }

        return value;
    }

    private String validatePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            throw new ValidationException(
                    "Телефон покупателя обязателен для заполнения"
            );
        }

        String value = phone.trim();

        if (value.length() > MAX_PHONE_LENGTH) {
            throw new ValidationException(
                    "Телефон не должен превышать 30 символов"
            );
        }

        return value;
    }

    private String validateOptional(
            String value,
            int maxLength,
            String fieldName
    ) {
        if (value == null || value.isBlank()) {
            return null;
        }

        String normalized = value.trim();

        if (normalized.length() > maxLength) {
            throw new ValidationException(
                    fieldName + " не должен превышать "
                            + maxLength + " символов"
            );
        }

        return normalized;
    }
}

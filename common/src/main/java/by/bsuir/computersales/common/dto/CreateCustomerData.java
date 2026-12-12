
package by.bsuir.computersales.common.dto;

import java.io.Serializable;

/**
 * Данные для регистрации нового покупателя.
 */
public record CreateCustomerData(
        String fullName,
        String phone,
        String email,
        String documentReference
) implements Serializable {

    private static final long serialVersionUID = 1L;
}

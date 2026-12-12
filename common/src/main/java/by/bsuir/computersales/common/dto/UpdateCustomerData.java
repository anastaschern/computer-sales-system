
package by.bsuir.computersales.common.dto;

import java.io.Serializable;

/**
 * Данные для изменения сведений о покупателе.
 */
public record UpdateCustomerData(
        Long customerId,
        String fullName,
        String phone,
        String email,
        String documentReference
) implements Serializable {

    private static final long serialVersionUID = 1L;
}

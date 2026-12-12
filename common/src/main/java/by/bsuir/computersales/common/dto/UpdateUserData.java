
package by.bsuir.computersales.common.dto;

import by.bsuir.computersales.common.model.RoleType;
import by.bsuir.computersales.common.util.ValidationUtils;

import java.io.Serializable;

/**
 * Данные для обновления пользователя.
 *
 * @param userId идентификатор пользователя
 * @param login новый логин
 * @param role новая роль
 * @param password новый пароль; null или пустая строка — оставить прежний
 */
public record UpdateUserData(
        Long userId,
        String login,
        RoleType role,
        String password
) implements Serializable {

    private static final long serialVersionUID = 1L;

    public UpdateUserData {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException(
                    "Идентификатор пользователя должен быть положительным"
            );
        }

        ValidationUtils.validateLogin(login);

        if (role == null) {
            throw new IllegalArgumentException(
                    "Роль пользователя не должна быть null"
            );
        }

        if (password != null && !password.isBlank()) {
            ValidationUtils.validatePassword(password);
        } else {
            password = null;
        }
    }

    @Override
    public String toString() {
        return "UpdateUserData[" +
                "userId=" + userId +
                ", login='" + login + '\'' +
                ", role=" + role +
                ", password=<скрыт>" +
                ']';
    }
}

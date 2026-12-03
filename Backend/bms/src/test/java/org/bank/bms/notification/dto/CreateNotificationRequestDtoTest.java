package org.bank.bms.notification.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.bank.bms.notification.entity.NotificationType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CreateNotificationRequestDtoTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidatorFactory() {
        factory.close();
    }

    @Test
    void validRequest_hasNoConstraintViolations() {
        CreateNotificationRequestDto dto = new CreateNotificationRequestDto(
                "Account update", "Your account was updated", NotificationType.ACCOUNT);

        assertThat(validator.validate(dto)).isEmpty();
    }

    @Test
    void blankTitle_isRejected() {
        CreateNotificationRequestDto dto = new CreateNotificationRequestDto(
                "  ", "Message", NotificationType.GENERAL);

        assertThat(validator.validate(dto)).anyMatch(v -> v.getPropertyPath().toString().equals("title"));
    }

    @Test
    void titleLongerThan150Characters_isRejected() {
        CreateNotificationRequestDto dto = new CreateNotificationRequestDto(
                "T".repeat(151), "Message", NotificationType.GENERAL);

        assertThat(validator.validate(dto)).anyMatch(v -> v.getPropertyPath().toString().equals("title"));
    }

    @Test
    void blankMessageAndNullType_areRejected() {
        CreateNotificationRequestDto dto = new CreateNotificationRequestDto(
                "Title", " ", null);

        assertThat(validator.validate(dto)).extracting(v -> v.getPropertyPath().toString())
                .contains("message", "notificationType");
    }
}

package com.kairos.auth;

import com.kairos.auth.dto.RegisterRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class RegisterRequestValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    @Test
    void acceptsValidRequestWithOptionalFieldsOmitted() {
        assertThat(violatedFields(new RegisterRequest("anna@example.com", "Passw0rd!x", "Anna", null, null)))
                .isEmpty();
    }

    @Test
    void acceptsKnownTimeZoneAndLocale() {
        assertThat(violatedFields(new RegisterRequest("anna@example.com", "Passw0rd!x", "Anna", "Europe/Kyiv", "en")))
                .isEmpty();
    }

    @Test
    void rejectsMalformedEmail() {
        assertThat(violatedFields(new RegisterRequest("not-an-email", "Passw0rd!x", "Anna", null, null)))
                .containsExactly("email");
    }

    @Test
    void rejectsPasswordWithoutDigit() {
        assertThat(violatedFields(new RegisterRequest("anna@example.com", "onlyletters", "Anna", null, null)))
                .containsExactly("password");
    }

    @Test
    void rejectsTooShortAndTooLongPassword() {
        assertThat(violatedFields(new RegisterRequest("anna@example.com", "a1", "Anna", null, null)))
                .containsExactly("password");
        assertThat(violatedFields(new RegisterRequest("anna@example.com", "a1".repeat(40), "Anna", null, null)))
                .containsExactly("password");
    }

    @Test
    void rejectsBlankFullName() {
        assertThat(violatedFields(new RegisterRequest("anna@example.com", "Passw0rd!x", " ", null, null)))
                .containsExactly("fullName");
    }

    @Test
    void rejectsUnknownTimeZoneAndLocale() {
        assertThat(violatedFields(new RegisterRequest("anna@example.com", "Passw0rd!x", "Anna", "Mars/Olympus", "fr")))
                .containsExactlyInAnyOrder("timeZone", "locale");
    }

    private static Set<String> violatedFields(RegisterRequest request) {
        return validator.validate(request).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(Collectors.toSet());
    }
}

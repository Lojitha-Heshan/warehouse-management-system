package com.scwms.common.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AudienceValidatorTest {

    @Test
    void constructor_withMissingOrBlankAudience_throwsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> new AudienceValidator(null));
        assertThrows(IllegalArgumentException.class, () -> new AudienceValidator(""));
        assertThrows(IllegalArgumentException.class, () -> new AudienceValidator("   "));
    }

    @Test
    void validate_withExpectedAudiencePresent_returnsSuccess() {
        AudienceValidator validator = new AudienceValidator("scwms-api");
        Jwt jwt = Jwt.withTokenValue("t")
                .header("alg", "none")
                .subject("user-1")
                .audience(List.of("account", "scwms-api"))
                .build();

        OAuth2TokenValidatorResult result = validator.validate(jwt);

        assertFalse(result.hasErrors());
    }

    @Test
    void validate_withWrongAudience_returnsInvalidTokenFailure() {
        AudienceValidator validator = new AudienceValidator("scwms-api");
        Jwt jwt = Jwt.withTokenValue("t")
                .header("alg", "none")
                .subject("user-1")
                .audience(List.of("other-api"))
                .build();

        OAuth2TokenValidatorResult result = validator.validate(jwt);

        assertTrue(result.hasErrors());
        OAuth2Error error = result.getErrors().iterator().next();
        assertEquals("invalid_token", error.getErrorCode());
        assertEquals("Token does not contain required audience: scwms-api", error.getDescription());
    }

    @Test
    void validate_withNoAudienceClaim_returnsInvalidTokenFailure() {
        AudienceValidator validator = new AudienceValidator("scwms-api");
        Jwt jwt = Jwt.withTokenValue("t")
                .header("alg", "none")
                .subject("user-1")
                .build();

        OAuth2TokenValidatorResult result = validator.validate(jwt);

        assertTrue(result.hasErrors());
        assertEquals("invalid_token", result.getErrors().iterator().next().getErrorCode());
    }
}

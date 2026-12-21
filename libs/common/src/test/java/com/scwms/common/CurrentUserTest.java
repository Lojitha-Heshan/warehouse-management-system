package com.scwms.common;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CurrentUserTest {

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void get_withAuthenticatedJwtAndPreferredUsername_returnsCurrentUser() {
        Jwt jwt = Jwt.withTokenValue("token-value")
                .header("alg", "none")
                .subject("user-123")
                .claim("preferred_username", "heshan")
                .build();
        JwtAuthenticationToken auth = new JwtAuthenticationToken(
                jwt,
                List.of(new SimpleGrantedAuthority(Roles.ROLE_ADMIN))
        );
        SecurityContextHolder.getContext().setAuthentication(auth);

        Optional<CurrentUser> result = CurrentUser.get();

        assertTrue(result.isPresent());
        CurrentUser user = result.get();
        assertEquals("user-123", user.userId());
        assertEquals("heshan", user.username());
        assertEquals(Set.of(Roles.ROLE_ADMIN), user.roles());
        assertTrue(user.hasRole(Roles.ADMIN));
        assertTrue(user.hasRole(Roles.ROLE_ADMIN));
        assertFalse(user.hasRole(Roles.ANALYST));
        assertThrows(UnsupportedOperationException.class, () -> user.roles().add(Roles.ROLE_ANALYST));
        assertEquals("heshan", CurrentUser.usernameOrSystem());
    }

    @Test
    void get_withBlankPreferredUsername_fallsBackToSubject() {
        Jwt jwt = Jwt.withTokenValue("token-value")
                .header("alg", "none")
                .subject("svc-456")
                .claim("preferred_username", "   ")
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));

        CurrentUser user = CurrentUser.get().orElseThrow();

        assertEquals("svc-456", user.userId());
        assertEquals("svc-456", user.username());
    }

    @Test
    void get_withoutAuthenticationOrNonJwtPrincipal_returnsEmptyAndSystemUsername() {
        assertTrue(CurrentUser.get().isEmpty());
        assertEquals("system", CurrentUser.usernameOrSystem());

        UsernamePasswordAuthenticationToken nonJwtAuth = new UsernamePasswordAuthenticationToken(
                "alice",
                "pw",
                List.of(new SimpleGrantedAuthority(Roles.ROLE_ADMIN))
        );
        SecurityContextHolder.getContext().setAuthentication(nonJwtAuth);

        assertTrue(CurrentUser.get().isEmpty());
        assertEquals("system", CurrentUser.usernameOrSystem());
    }

    @Test
    void get_withUnauthenticatedToken_returnsEmpty() {
        UsernamePasswordAuthenticationToken unauthenticated = new UsernamePasswordAuthenticationToken("bob", "pw");
        SecurityContextHolder.getContext().setAuthentication(unauthenticated);

        assertTrue(CurrentUser.get().isEmpty());
    }
}

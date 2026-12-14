package com.scwms.common;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Immutable representation of the currently authenticated caller extracted from JWT.
 */
public record CurrentUser(
        String userId,
        String username,
        Set<String> roles
) {
    public static Optional<CurrentUser> get() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof Jwt jwt)) {
            return Optional.empty();
        }

        String subject = jwt.getSubject();
        String preferredUsername = jwt.getClaimAsString("preferred_username");
        String resolvedName = (preferredUsername != null && !preferredUsername.isBlank())
                ? preferredUsername
                : subject;

        Set<String> authorities = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toUnmodifiableSet());

        return Optional.of(new CurrentUser(subject, resolvedName, authorities));
    }

    /**
     * Used by audit trails and JPA auditing; falls back to "system" for background jobs.
     */
    public static String usernameOrSystem() {
        return get().map(CurrentUser::username).orElse("system");
    }

    public boolean hasRole(String rawRole) {
        String expected = rawRole.startsWith("ROLE_") ? rawRole : "ROLE_" + rawRole;
        return roles.contains(expected);
    }
}
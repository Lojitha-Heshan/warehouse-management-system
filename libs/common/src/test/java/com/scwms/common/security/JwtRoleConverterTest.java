package com.scwms.common.security;

import com.scwms.common.Roles;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Arrays;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtRoleConverterTest {

    private final JwtRoleConverter converter = new JwtRoleConverter();

    @Test
    void convert_whenRealmAccessMissingOrInvalid_returnsEmptyList() {
        Jwt noClaim = Jwt.withTokenValue("t").header("alg", "none").subject("u1").build();
        Jwt nonMap = Jwt.withTokenValue("t").header("alg", "none").subject("u1")
                .claim("realm_access", "ADMIN")
                .build();
        Jwt nonListRoles = Jwt.withTokenValue("t").header("alg", "none").subject("u1")
                .claim("realm_access", Map.of("roles", "ADMIN"))
                .build();

        assertTrue(converter.convert(noClaim).isEmpty());
        assertTrue(converter.convert(nonMap).isEmpty());
        assertTrue(converter.convert(nonListRoles).isEmpty());
    }

    @Test
    void convert_filtersNonStringsPrefixesRawRolesAndDeduplicates() {
        Jwt jwt = Jwt.withTokenValue("t")
                .header("alg", "none")
                .subject("u1")
                .claim("realm_access", Map.of(
                        "roles",
                        Arrays.asList(Roles.ADMIN, Roles.ROLE_ADMIN, Roles.ROLE_ANALYST, 42, null)
                ))
                .build();

        Collection<GrantedAuthority> authorities = converter.convert(jwt);
        Set<String> names = authorities.stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());

        assertEquals(Set.of(Roles.ROLE_ADMIN, Roles.ROLE_ANALYST), names);
        assertThrows(UnsupportedOperationException.class, authorities::clear);
    }
}

package com.ielts.platform.business.identity.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CurrentUserTest {

    private static final UUID USER_ID = UUID.fromString("0f8fad5b-d9cb-469f-a165-70867728950e");

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void requireUserIdThrowsWhenNoAuthentication() {
        SecurityContextHolder.clearContext();

        assertThatThrownBy(CurrentUser::requireUserId)
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(CurrentUser::requireRole)
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void resolvesUserIdFromJwtClaims() {
        authenticate(jwt(USER_ID.toString()), roleAuthorities(UserRole.STUDENT));

        assertThat(CurrentUser.requireUserId()).isEqualTo(USER_ID);
        assertThat(CurrentUser.requireRole()).isEqualTo(UserRole.STUDENT);
    }

    @Test
    void requireRoleReturnsAdminForAdminAuthority() {
        authenticate(jwt(USER_ID.toString()), roleAuthorities(UserRole.ADMIN));

        assertThat(CurrentUser.requireRole()).isEqualTo(UserRole.ADMIN);
        assertThat(CurrentUser.requireAdmin()).isEqualTo(UserRole.ADMIN);
    }

    @Test
    void requireAdminDeniesStudentWithAccessDenied() {
        authenticate(jwt(USER_ID.toString()), roleAuthorities(UserRole.STUDENT));

        assertThatThrownBy(CurrentUser::requireAdmin)
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void requireOpsReturnsOpsForOpsAuthorityOnly() {
        authenticate(jwt(USER_ID.toString()), roleAuthorities(UserRole.OPS));

        assertThat(CurrentUser.requireOps()).isEqualTo(UserRole.OPS);
        assertThatThrownBy(CurrentUser::requireAdmin)
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void requireOpsDeniesAdminAndStudentWithAccessDenied() {
        authenticate(jwt(USER_ID.toString()), roleAuthorities(UserRole.ADMIN));
        assertThatThrownBy(CurrentUser::requireOps)
                .isInstanceOf(AccessDeniedException.class);

        authenticate(jwt(USER_ID.toString()), roleAuthorities(UserRole.STUDENT));
        assertThatThrownBy(CurrentUser::requireOps)
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void requireRoleDeniesWhenNoRoleAuthorityIsGranted() {
        authenticate(jwt(USER_ID.toString()), List.of());

        assertThat(CurrentUser.requireUserId()).isEqualTo(USER_ID);
        assertThatThrownBy(CurrentUser::requireRole)
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(CurrentUser::requireAdmin)
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void rejectsNonUuidSubject() {
        authenticate(jwt("not-a-uuid"), roleAuthorities(UserRole.STUDENT));

        assertThatThrownBy(CurrentUser::requireUserId)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("sub");
    }

    private static Collection<GrantedAuthority> roleAuthorities(UserRole role) {
        return List.of(new SimpleGrantedAuthority(RoleAuthority.of(role)));
    }

    private static Jwt jwt(String subject) {
        return Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .claim("sub", subject)
                .build();
    }

    private static void authenticate(Jwt jwt, Collection<GrantedAuthority> authorities) {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, authorities));
    }
}

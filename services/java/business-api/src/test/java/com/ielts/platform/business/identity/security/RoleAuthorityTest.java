package com.ielts.platform.business.identity.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RoleAuthorityTest {

    @Test
    void roleAuthorityUsesSinglePrefixAndEnumName() {
        assertThat(UserRole.values())
                .containsExactly(UserRole.STUDENT, UserRole.ADMIN, UserRole.OPS);
        assertThat(RoleAuthority.PREFIX).isEqualTo("ROLE_");
        assertThat(RoleAuthority.of(UserRole.STUDENT)).isEqualTo("ROLE_STUDENT");
        assertThat(RoleAuthority.of(UserRole.ADMIN)).isEqualTo("ROLE_ADMIN");
        assertThat(RoleAuthority.of(UserRole.OPS)).isEqualTo("ROLE_OPS");
    }

    @Test
    void roleAuthorityRejectsNullRole() {
        assertThatThrownBy(() -> RoleAuthority.of(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void jwtPropertiesDefaultsRoleClaimToRole() {
        JwtProperties properties = new JwtProperties();
        assertThat(properties.getRoleClaim()).isEqualTo("role");
        properties.setRoleClaim("  ");
        assertThat(properties.getRoleClaim()).isEqualTo("role");
        properties.setRoleClaim("custom_role");
        assertThat(properties.getRoleClaim()).isEqualTo("custom_role");
    }

    @Test
    void securityPathsKeepAllowListAndAdminPrefixCentralized() {
        assertThat(SecurityPaths.HEALTH).isEqualTo("/api/v1/health");
        assertThat(SecurityPaths.ACTUATOR_HEALTH).isEqualTo("/actuator/health");
        assertThat(SecurityPaths.ACTUATOR_HEALTH_SUBPATHS).isEqualTo("/actuator/health/**");
        assertThat(SecurityPaths.AUTH_REGISTER).isEqualTo("/api/v1/auth/register");
        assertThat(SecurityPaths.AUTH_LOGIN).isEqualTo("/api/v1/auth/login");
        assertThat(SecurityPaths.AUTH_REFRESH).isEqualTo("/api/v1/auth/refresh");
        assertThat(SecurityPaths.ADMIN_PREFIX).isEqualTo("/api/v1/admin/**");
        assertThat(SecurityPaths.OPS_PREFIX).isEqualTo("/api/v1/ops/**");
    }
}

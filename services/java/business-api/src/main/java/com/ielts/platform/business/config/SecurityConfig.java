package com.ielts.platform.business.config;

import com.ielts.platform.business.identity.security.ApiAccessDeniedHandler;
import com.ielts.platform.business.identity.security.ApiAuthenticationEntryPoint;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.JwtAudienceValidator;
import com.ielts.platform.business.identity.security.JwtProperties;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.SecurityPaths;
import com.ielts.platform.business.identity.security.UserRole;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Stateless JWT resource-server security for business-api (T04 / R5.1).
 *
 * <p>Allow-list is exact to method + path. Admin endpoints require {@code ROLE_ADMIN}; every other
 * request requires authentication, including {@code POST /api/v1/auth/logout} (it must know the
 * caller to validate refresh-token ownership). The allow-list is code-only, never environment
 * configurable.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class SecurityConfig {

    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final String DEVELOPMENT = "development";
    /**
     * 本地前端两种写法都要放行：浏览器地址栏里 localhost 与 127.0.0.1 会被当作不同来源，
     * 只放行其中一个会让另一种写法登录时收到 "Invalid CORS request" 403。
     */
    private static final List<String> DEVELOPMENT_ORIGINS = List.of(
            "http://localhost:5173",
            "http://127.0.0.1:5173");
    private static final long CORS_MAX_AGE_SECONDS = 3600L;

    @Bean
    public JwtDecoder jwtDecoder(JwtProperties properties) {
        SecretKey secretKey = new SecretKeySpec(
                properties.getSecret().getBytes(StandardCharsets.UTF_8), HMAC_SHA256);
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

        JwtTimestampValidator timestampValidator = new JwtTimestampValidator();
        // Reject tokens without an exp claim instead of accepting them indefinitely.
        timestampValidator.setAllowEmptyExpiryClaim(false);

        OAuth2TokenValidator<Jwt> validators = new DelegatingOAuth2TokenValidator<>(
                timestampValidator,
                new JwtIssuerValidator(properties.getIssuer()),
                new JwtAudienceValidator(properties.getAudience()));
        decoder.setJwtValidator(validators);
        return decoder;
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter(JwtProperties properties) {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        // Use the "sub" claim (user id) as the authentication principal name.
        converter.setPrincipalClaimName(CurrentUser.USER_ID_CLAIM);
        // Role is the sole authority source. Unknown or missing role claim grants no authority
        // (default deny: no STUDENT fallback).
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            String roleValue = jwt.getClaimAsString(properties.getRoleClaim());
            for (UserRole role : UserRole.values()) {
                if (role.name().equals(roleValue)) {
                    return List.<GrantedAuthority>of(new SimpleGrantedAuthority(RoleAuthority.of(role)));
                }
            }
            return List.of();
        });
        return converter;
    }

    @Bean
    public ApiAuthenticationEntryPoint apiAuthenticationEntryPoint() {
        return new ApiAuthenticationEntryPoint();
    }

    @Bean
    public ApiAccessDeniedHandler apiAccessDeniedHandler() {
        return new ApiAccessDeniedHandler();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtDecoder jwtDecoder,
            JwtAuthenticationConverter jwtAuthenticationConverter,
            ApiAuthenticationEntryPoint authenticationEntryPoint,
            ApiAccessDeniedHandler accessDeniedHandler,
            Environment environment
    ) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.GET, SecurityPaths.HEALTH).permitAll()
                        .requestMatchers(SecurityPaths.ACTUATOR_HEALTH, SecurityPaths.ACTUATOR_HEALTH_SUBPATHS).permitAll()
                        .requestMatchers(HttpMethod.POST, SecurityPaths.AUTH_REGISTER).permitAll()
                        .requestMatchers(HttpMethod.POST, SecurityPaths.AUTH_LOGIN).permitAll()
                        .requestMatchers(HttpMethod.POST, SecurityPaths.AUTH_REFRESH).permitAll()
                        // 素材文件只读访问：音频/图片需要被 <audio>/<img> 直接加载，不经过 Bearer 头。
                        .requestMatchers(HttpMethod.GET, SecurityPaths.MEDIA_PREFIX).permitAll()
                        // 运维端与业务管理端互斥：/api/v1/ops/** 只给 OPS，必须写在 ADMIN 规则之前。
                        .requestMatchers(SecurityPaths.OPS_PREFIX)
                        .hasAuthority(RoleAuthority.of(UserRole.OPS))
                        // Administrator question-bank management: exact ADMIN-only prefix.
                        .requestMatchers(SecurityPaths.ADMIN_PRACTICE)
                        .hasAuthority(RoleAuthority.of(UserRole.ADMIN))
                        // Administrator exam-paper management: exact ADMIN-only prefix.
                        .requestMatchers(SecurityPaths.ADMIN_PAPERS)
                        .hasAuthority(RoleAuthority.of(UserRole.ADMIN))
                        // Administrator vocabulary management: exact ADMIN-only prefix.
                        .requestMatchers(SecurityPaths.ADMIN_VOCABULARY)
                        .hasAuthority(RoleAuthority.of(UserRole.ADMIN))
                        // Administrator asset uploads and library: exact ADMIN-only prefix.
                        .requestMatchers(SecurityPaths.ADMIN_ASSETS)
                        .hasAuthority(RoleAuthority.of(UserRole.ADMIN))
                        // Equivalent to hasRole("ADMIN") without repeating the role name literal.
                        .requestMatchers(SecurityPaths.ADMIN_PREFIX)
                        .hasAuthority(RoleAuthority.of(UserRole.ADMIN))
                        // Practice is learner-only: an ADMIN token must not read another learner's data.
                        .requestMatchers(SecurityPaths.PRACTICE_PREFIX)
                        .hasAuthority(RoleAuthority.of(UserRole.STUDENT))
                        // Vocabulary is learner-only: an ADMIN token must not read another learner's progress.
                        .requestMatchers(SecurityPaths.VOCABULARY_PREFIX)
                        .hasAuthority(RoleAuthority.of(UserRole.STUDENT))
                        // Whole-paper mock exams are learner-only as well.
                        .requestMatchers(SecurityPaths.PAPERS_PREFIX)
                        .hasAuthority(RoleAuthority.of(UserRole.STUDENT))
                        // Paper attempts live under their own prefix, which is likewise
                        // learner-only: an ADMIN token must never read a learner's attempt.
                        .requestMatchers(SecurityPaths.PAPER_SESSIONS_PREFIX)
                        .hasAuthority(RoleAuthority.of(UserRole.STUDENT))
                        // Learning goals are learner-only: goals always belong to the caller.
                        .requestMatchers(SecurityPaths.GOALS)
                        .hasAuthority(RoleAuthority.of(UserRole.STUDENT))
                        // The learner dashboard aggregates the caller's own learning data.
                        .requestMatchers(SecurityPaths.DASHBOARD)
                        .hasAuthority(RoleAuthority.of(UserRole.STUDENT))
                        // Writing reviews are learner-only: an ADMIN token must never read them.
                        .requestMatchers(SecurityPaths.WRITING_PREFIX)
                        .hasAuthority(RoleAuthority.of(UserRole.STUDENT))
                        .anyRequest().authenticated())
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt
                                .decoder(jwtDecoder)
                                .jwtAuthenticationConverter(jwtAuthenticationConverter))
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler));

        if (DEVELOPMENT.equals(environment.getProperty("app.environment", DEVELOPMENT))) {
            http.cors(cors -> cors.configurationSource(developmentCorsConfigurationSource()));
        }
        return http.build();
    }

    private static CorsConfigurationSource developmentCorsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(DEVELOPMENT_ORIGINS);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        configuration.setExposedHeaders(List.of("X-Request-Id", "X-Trace-Id"));
        configuration.setAllowCredentials(false);
        configuration.setMaxAge(CORS_MAX_AGE_SECONDS);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}

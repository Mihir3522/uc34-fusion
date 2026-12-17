package com.amnex.uc34.equipment.config;

import com.amnex.uc34.equipment.user.CustomRoleService;
import com.amnex.uc34.equipment.user.Permissions;
import com.amnex.uc34.equipment.user.RoleCatalogue;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Every /api call needs a valid Keycloak JWT; checks are done per endpoint with @PreAuthorize.
 * Authorities are ROLE_x for each realm role and P_x for each permission the user holds, whether it
 * comes from a built-in role or from a custom role defined by an administrator.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    public static final String ANY_ROLE =
            "hasAnyRole('OPERATOR','RELIABILITY_ENGINEER','PLANT_MANAGER','ADMIN')";

    private final CustomRoleService customRoles;

    public SecurityConfig(CustomRoleService customRoles) {
        this.customRoles = customRoles;
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                .requestMatchers("/actuator/health/**", "/actuator/prometheus").permitAll()
                .requestMatchers("/api/**").authenticated()
                .anyRequest().denyAll())
            .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(jwtAuthConverter())));
        return http.build();
    }

    @Bean
    JwtAuthenticationConverter jwtAuthConverter() {
        JwtAuthenticationConverter c = new JwtAuthenticationConverter();
        c.setJwtGrantedAuthoritiesConverter(this::authorities);
        c.setPrincipalClaimName("preferred_username");
        return c;
    }

    private Collection<GrantedAuthority> authorities(Jwt jwt) {
        List<GrantedAuthority> out = new ArrayList<>(realmRoles(jwt));
        List<String> builtIn = new ArrayList<>();
        for (GrantedAuthority a : out) {
            String role = a.getAuthority().substring("ROLE_".length());
            if (RoleCatalogue.ROLES.containsKey(role)) {
                builtIn.add(role);
            }
        }
        if (builtIn.isEmpty()) {
            return out;
        }
        String username = jwt.getClaimAsString("preferred_username");
        for (String p : Permissions.effective(builtIn, customRoles.permissionsOf(username))) {
            out.add(new SimpleGrantedAuthority("P_" + p));
        }
        return out;
    }

    static Collection<GrantedAuthority> realmRoles(Jwt jwt) {
        Map<String, Object> realm = jwt.getClaimAsMap("realm_access");
        if (realm == null || !(realm.get("roles") instanceof List<?> roles)) {
            return List.of();
        }
        return roles.stream().map(r -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + r)).toList();
    }
}

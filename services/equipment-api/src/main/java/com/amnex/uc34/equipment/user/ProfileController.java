package com.amnex.uc34.equipment.user;

import com.amnex.uc34.equipment.audit.AuditService;
import com.amnex.uc34.equipment.user.RoleCatalogue.RoleInfo;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in user's profile, the role matrix, and sign-in / sign-out entries in the audit trail. */
@RestController
public class ProfileController {
    private final AuditService audit;
    private final CustomRoleService customRoles;

    public ProfileController(AuditService audit, CustomRoleService customRoles) {
        this.audit = audit;
        this.customRoles = customRoles;
    }

    /** Who am I: identity from the token, roles, and what those roles are responsible for. */
    @GetMapping("/api/v1/me")
    public Map<String, Object> me(@AuthenticationPrincipal Jwt jwt) {
        List<String> roles = roles(jwt);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("username", name(jwt));
        m.put("firstName", claim(jwt, "given_name"));
        m.put("lastName", claim(jwt, "family_name"));
        m.put("email", claim(jwt, "email"));
        m.put("roles", roles);
        m.put("roleDetails", roles.stream().map(RoleCatalogue.ROLES::get).toList());
        m.put("customRoles", roles.isEmpty() ? List.of() : customRoles.rolesOf(name(jwt)));
        m.put("permissions", roles.isEmpty() ? List.of()
                : List.copyOf(Permissions.effective(roles, customRoles.permissionsOf(name(jwt)))));
        m.put("sessionExpiresAt", jwt.getExpiresAt() == null ? null : jwt.getExpiresAt().toString());
        return m;
    }

    @GetMapping("/api/v1/roles")
    public Collection<RoleInfo> roleMatrix() {
        return RoleCatalogue.ROLES.values();
    }

    /** Called by the dashboard once after sign-in and once before sign-out. */
    @PostMapping("/api/v1/me/session/{event}")
    public Map<String, String> session(@PathVariable String event, @AuthenticationPrincipal Jwt jwt) {
        String action = "logout".equals(event) ? "session.sign-out" : "session.sign-in";
        audit.record(name(jwt), action, "user", name(jwt), Map.of("roles", roles(jwt)));
        return Map.of("recorded", action);
    }

    private static List<String> roles(Jwt jwt) {
        Map<String, Object> realm = jwt.getClaimAsMap("realm_access");
        if (realm == null || !(realm.get("roles") instanceof List<?> all)) {
            return List.of();
        }
        return RoleCatalogue.ROLES.keySet().stream().filter(all::contains).toList();
    }

    private static String name(Jwt jwt) {
        String n = jwt.getClaimAsString("preferred_username");
        return n != null ? n : jwt.getSubject();
    }

    private static String claim(Jwt jwt, String key) {
        String v = jwt.getClaimAsString(key);
        return v == null ? "" : v;
    }
}

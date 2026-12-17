package com.amnex.uc34.equipment.user;

import com.amnex.uc34.equipment.audit.AuditService;
import java.security.Principal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** User management for administrators. Every change is audited; passwords are never stored or logged here. */
@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class UserAdminController {
    private final KeycloakAdminClient kc;
    private final AuditService audit;

    public UserAdminController(KeycloakAdminClient kc, AuditService audit) {
        this.kc = kc;
        this.audit = audit;
    }

    public record UserView(String id, String username, String firstName, String lastName, String email,
                           boolean enabled, List<String> roles) {
    }

    public record CreateRequest(String username, String firstName, String lastName, String email,
                                List<String> roles) {
    }

    public record RolesRequest(List<String> roles) {
    }

    /** Returned once after create or reset; the user must change it at first sign-in. */
    public record IssuedPassword(UserView user, String temporaryPassword) {
    }

    @GetMapping
    public List<UserView> list() {
        return guard(() -> {
            List<UserView> out = new ArrayList<>();
            for (Map<String, Object> u : kc.users()) {
                String username = String.valueOf(u.get("username"));
                if (username.startsWith("service-account-")) {
                    continue;
                }
                out.add(view(u, heldRoles(String.valueOf(u.get("id")))));
            }
            out.sort((a, b) -> a.username().compareTo(b.username()));
            return out;
        });
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public IssuedPassword create(@RequestBody CreateRequest req, Principal who) {
        return guard(() -> {
            UserRules.checkNewUser(req.username(), req.email(), req.roles());
            String password = UserRules.temporaryPassword();
            Map<String, Object> rep = new LinkedHashMap<>();
            rep.put("username", req.username());
            rep.put("email", req.email());
            rep.put("firstName", req.firstName() == null ? "" : req.firstName());
            rep.put("lastName", req.lastName() == null ? "" : req.lastName());
            rep.put("enabled", true);
            rep.put("emailVerified", true);
            rep.put("credentials", List.of(Map.of("type", "password", "value", password, "temporary", true)));
            String id = kc.createUser(rep);
            kc.addRoles(id, grantable(id, req.roles()));
            audit.record(who.getName(), "user.create", "user", req.username(), Map.of("roles", req.roles()));
            return new IssuedPassword(new UserView(id, req.username(), req.firstName(), req.lastName(), req.email(),
                    true, UserRules.sortedRoles(req.roles())), password);
        });
    }

    @PutMapping("/{id}/roles")
    public UserView setRoles(@PathVariable String id, @RequestBody RolesRequest req, Principal who) {
        return guard(() -> {
            UserRules.checkRoles(req.roles());
            Map<String, Object> u = kc.user(id);
            UserRules.checkNotSelfLockout(who.getName(), String.valueOf(u.get("username")), false, req.roles());
            List<Map<String, Object>> current = kc.rolesOf(id).stream()
                    .filter(r -> RoleCatalogue.ROLES.containsKey(String.valueOf(r.get("name")))).toList();
            kc.removeRoles(id, current.stream().filter(r -> !req.roles().contains(String.valueOf(r.get("name"))))
                    .toList());
            Set<String> have = new TreeSet<>();
            current.forEach(r -> have.add(String.valueOf(r.get("name"))));
            kc.addRoles(id, grantable(id, req.roles().stream().filter(r -> !have.contains(r)).toList()));
            kc.logoutUser(id);
            audit.record(who.getName(), "user.roles", "user", String.valueOf(u.get("username")),
                    Map.of("from", List.copyOf(have), "to", req.roles()));
            return view(u, Set.copyOf(req.roles()));
        });
    }

    @PostMapping("/{id}/disable")
    public UserView disable(@PathVariable String id, Principal who) {
        return setEnabled(id, false, who);
    }

    @PostMapping("/{id}/enable")
    public UserView enable(@PathVariable String id, Principal who) {
        return setEnabled(id, true, who);
    }

    @PostMapping("/{id}/reset-password")
    public IssuedPassword resetPassword(@PathVariable String id, Principal who) {
        return guard(() -> {
            Map<String, Object> u = kc.user(id);
            String password = UserRules.temporaryPassword();
            kc.resetPassword(id, password, true);
            kc.logoutUser(id);
            audit.record(who.getName(), "user.reset-password", "user", String.valueOf(u.get("username")), Map.of());
            return new IssuedPassword(view(u, heldRoles(id)), password);
        });
    }

    private UserView setEnabled(String id, boolean enabled, Principal who) {
        return guard(() -> {
            Map<String, Object> u = kc.user(id);
            UserRules.checkNotSelfLockout(who.getName(), String.valueOf(u.get("username")), !enabled, null);
            kc.updateUser(id, Map.of("enabled", enabled));
            if (!enabled) {
                kc.logoutUser(id);
            }
            audit.record(who.getName(), enabled ? "user.enable" : "user.disable", "user",
                    String.valueOf(u.get("username")), Map.of());
            Map<String, Object> copy = new LinkedHashMap<>(u);
            copy.put("enabled", enabled);
            return view(copy, heldRoles(id));
        });
    }

    private static UserView view(Map<String, Object> u, Set<String> roles) {
        return new UserView(String.valueOf(u.get("id")), String.valueOf(u.get("username")), str(u.get("firstName")),
                str(u.get("lastName")), str(u.get("email")), Boolean.TRUE.equals(u.get("enabled")),
                UserRules.sortedRoles(roles));
    }

    /** The application roles a user holds, read per user (needs only view-users). */
    private Set<String> heldRoles(String userId) {
        Set<String> held = new TreeSet<>();
        for (Map<String, Object> r : kc.rolesOf(userId)) {
            String name = String.valueOf(r.get("name"));
            if (RoleCatalogue.ROLES.containsKey(name)) {
                held.add(name);
            }
        }
        return held;
    }

    /** Role representations (id and name) for the wanted roles, taken from what the user may be given. */
    private List<Map<String, Object>> grantable(String userId, List<String> wanted) {
        if (wanted.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> found = kc.availableRoles(userId).stream()
                .filter(r -> wanted.contains(String.valueOf(r.get("name")))).toList();
        if (found.size() != wanted.size()) {
            throw new IllegalStateException("identity provider does not offer every requested role");
        }
        return found;
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }

    private static <T> T guard(java.util.function.Supplier<T> action) {
        try {
            return action.get();
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
        }
    }
}

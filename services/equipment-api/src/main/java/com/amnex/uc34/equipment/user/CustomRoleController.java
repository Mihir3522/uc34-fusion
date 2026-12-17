package com.amnex.uc34.equipment.user;

import com.amnex.uc34.equipment.audit.AuditService;
import java.security.Principal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Role creation: administrators define custom roles, choose their permissions and give them to users. */
@RestController
@RequestMapping("/api/v1/admin/custom-roles")
@PreAuthorize("hasRole('ADMIN')")
public class CustomRoleController {
    private final CustomRoleService roles;
    private final AuditService audit;

    public CustomRoleController(CustomRoleService roles, AuditService audit) {
        this.roles = roles;
        this.audit = audit;
    }

    public record RoleRequest(String name, String title, String description, List<String> permissions) {
    }

    public record AssignRequest(List<String> roles) {
    }

    /** The permission catalogue and every custom role with its members. */
    @GetMapping
    public Map<String, Object> list() {
        List<Map<String, String>> catalogue = new ArrayList<>();
        Permissions.DELEGABLE.forEach((code, label) -> catalogue.add(Map.of("code", code, "label", label)));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("permissions", catalogue);
        out.put("roles", roles.list());
        return out;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String, Object> create(@RequestBody RoleRequest req, Principal who) {
        check(req.name(), req);
        if (roles.exists(req.name())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "a role with this name already exists");
        }
        roles.create(req.name(), req.title(), req.description(), req.permissions(), who.getName());
        audit.record(who.getName(), "role.create", "role", req.name(), Map.of("permissions", req.permissions()));
        return list();
    }

    @PutMapping("/{name}")
    @Transactional
    public Map<String, Object> update(@PathVariable String name, @RequestBody RoleRequest req, Principal who) {
        check(name, req);
        requireExists(name);
        roles.update(name, req.title(), req.description(), req.permissions());
        audit.record(who.getName(), "role.update", "role", name, Map.of("permissions", req.permissions()));
        return list();
    }

    @DeleteMapping("/{name}")
    @Transactional
    public Map<String, Object> delete(@PathVariable String name, Principal who) {
        requireExists(name);
        roles.delete(name);
        audit.record(who.getName(), "role.delete", "role", name, Map.of());
        return list();
    }

    /** Replaces the custom roles of one user. */
    @PutMapping("/assignments/{username}")
    @Transactional
    public Map<String, Object> assign(@PathVariable String username, @RequestBody AssignRequest req,
                                      Principal who) {
        if (!username.matches("[A-Za-z0-9][A-Za-z0-9._-]{2,31}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid username");
        }
        List<String> wanted = req.roles() == null ? List.of() : req.roles().stream().distinct().toList();
        for (String r : wanted) {
            requireExists(r);
        }
        roles.assign(username, wanted, who.getName());
        audit.record(who.getName(), "user.custom-roles", "user", username.toLowerCase(), Map.of("roles", wanted));
        return list();
    }

    private void requireExists(String name) {
        if (name == null || !name.matches("[A-Z][A-Z0-9_]{2,31}") || !roles.exists(name)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "no such role");
        }
    }

    private static void check(String name, RoleRequest req) {
        try {
            Permissions.checkRole(name, req.title(), req.description(), req.permissions());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }
}

package com.amnex.uc34.equipment.user;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Custom roles and who holds them. Permission look-ups are cached briefly because every API call needs them. */
@Component
public class CustomRoleService {
    private static final long CACHE_MS = 10_000;

    private record Cached(long expiresAtMs, Set<String> permissions) {
    }

    private final JdbcTemplate jdbc;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    public CustomRoleService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Permission codes granted to this user by custom roles. Never throws: a failed look-up grants nothing. */
    public Set<String> permissionsOf(String username) {
        if (username == null || username.isBlank()) {
            return Set.of();
        }
        String key = username.toLowerCase();
        long now = System.currentTimeMillis();
        Cached hit = cache.get(key);
        if (hit != null && now < hit.expiresAtMs()) {
            return hit.permissions();
        }
        Set<String> granted = new TreeSet<>();
        try {
            List<String> stored = jdbc.queryForList(
                    "select r.permissions from equipment.user_custom_role u"
                            + " join equipment.custom_role r on r.name = u.role_name where u.username = ?",
                    String.class, key);
            for (String s : stored) {
                granted.addAll(Permissions.split(s));
            }
        } catch (RuntimeException e) {
            return Set.of();
        }
        cache.put(key, new Cached(now + CACHE_MS, granted));
        return granted;
    }

    public List<String> rolesOf(String username) {
        return jdbc.queryForList(
                "select role_name from equipment.user_custom_role where username = ? order by role_name",
                String.class, username.toLowerCase());
    }

    /** Every custom role with its permissions and the users who hold it. */
    public List<Map<String, Object>> list() {
        Map<String, List<String>> members = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbc.queryForList(
                "select role_name, username from equipment.user_custom_role order by username")) {
            members.computeIfAbsent(String.valueOf(row.get("role_name")), k -> new ArrayList<>())
                    .add(String.valueOf(row.get("username")));
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : jdbc.queryForList(
                "select name, title, description, permissions, created_by from equipment.custom_role order by name")) {
            String name = String.valueOf(row.get("name"));
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", name);
            m.put("title", row.get("title"));
            m.put("description", row.get("description") == null ? "" : row.get("description"));
            m.put("permissions", Permissions.split(String.valueOf(row.get("permissions"))));
            m.put("createdBy", row.get("created_by"));
            m.put("users", members.getOrDefault(name, List.of()));
            out.add(m);
        }
        return out;
    }

    public boolean exists(String name) {
        Integer n = jdbc.queryForObject("select count(*) from equipment.custom_role where name = ?", Integer.class,
                name);
        return n != null && n > 0;
    }

    public void create(String name, String title, String description, List<String> permissions, String actor) {
        jdbc.update("insert into equipment.custom_role (name, title, description, permissions, created_by)"
                + " values (?, ?, ?, ?, ?)", name, title.trim(), description, Permissions.join(permissions), actor);
        cache.clear();
    }

    public void update(String name, String title, String description, List<String> permissions) {
        jdbc.update("update equipment.custom_role set title = ?, description = ?, permissions = ? where name = ?",
                title.trim(), description, Permissions.join(permissions), name);
        cache.clear();
    }

    public void delete(String name) {
        jdbc.update("delete from equipment.custom_role where name = ?", name);
        cache.clear();
    }

    /** Replaces the custom roles held by one user. */
    public void assign(String username, List<String> roleNames, String actor) {
        String key = username.toLowerCase();
        jdbc.update("delete from equipment.user_custom_role where username = ?", key);
        for (String role : roleNames) {
            jdbc.update("insert into equipment.user_custom_role (username, role_name, assigned_by) values (?, ?, ?)",
                    key, role, actor);
        }
        cache.clear();
    }
}

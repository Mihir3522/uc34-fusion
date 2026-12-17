package com.amnex.uc34.equipment.user;

import java.security.SecureRandom;
import java.util.Collection;
import java.util.List;

/** User-management rules (framework-free). */
public final class UserRules {
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private UserRules() {
    }

    public static void checkNewUser(String username, String email, Collection<String> roles) {
        if (username == null || !username.matches("[a-z0-9][a-z0-9._-]{2,31}")) {
            throw new IllegalArgumentException(
                    "username: 3 to 32 characters; lower-case letters, digits, dot, dash or underscore");
        }
        if (email == null || !email.matches("[^@\\s]{1,64}@[^@\\s]{1,190}\\.[A-Za-z]{2,24}")) {
            throw new IllegalArgumentException("a valid email address is required");
        }
        checkRoles(roles);
    }

    public static void checkRoles(Collection<String> roles) {
        if (roles == null || roles.isEmpty()) {
            throw new IllegalArgumentException("at least one role is required");
        }
        for (String r : roles) {
            if (!RoleCatalogue.ROLES.containsKey(r)) {
                throw new IllegalArgumentException("unknown role " + r);
            }
        }
    }

    /** An administrator cannot lock themselves out. */
    public static void checkNotSelfLockout(String actor, String targetUsername, boolean disabling,
                                           Collection<String> newRoles) {
        if (actor == null || !actor.equalsIgnoreCase(targetUsername)) {
            return;
        }
        if (disabling) {
            throw new IllegalArgumentException("you cannot disable your own account");
        }
        if (newRoles != null && !newRoles.contains("ADMIN")) {
            throw new IllegalArgumentException("you cannot remove the Administrator role from yourself");
        }
    }

    /** 14-character temporary password; the user must change it at first sign-in. */
    public static String temporaryPassword() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 14; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    public static List<String> sortedRoles(Collection<String> roles) {
        return RoleCatalogue.ROLES.keySet().stream().filter(roles::contains).toList();
    }
}

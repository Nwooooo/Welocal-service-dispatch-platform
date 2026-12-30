package com.johnprice.dispatch.security;

import com.johnprice.dispatch.common.BusinessException;

/**
 * Password strength for newly set passwords (change-password / future account
 * creation). Existing demo accounts keep working; the policy only applies
 * when a password is set, never at login time.
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 10;

    private PasswordPolicy() {
    }

    public static void validate(String password) {
        if (password == null || password.length() < MIN_LENGTH) {
            throw BusinessException.badRequest("password must be at least " + MIN_LENGTH + " characters");
        }
        boolean letter = password.chars().anyMatch(Character::isLetter);
        boolean digit = password.chars().anyMatch(Character::isDigit);
        if (!letter || !digit) {
            throw BusinessException.badRequest("password must contain both letters and digits");
        }
    }
}

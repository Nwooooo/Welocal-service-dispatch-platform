package com.johnprice.dispatch.security;

import com.johnprice.dispatch.common.BusinessException;
import com.johnprice.dispatch.domain.Role;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public record CurrentUser(long userId, long tenantId, String username, Role role) {

    public static CurrentUser require() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof CurrentUser user)) {
            throw BusinessException.forbidden("not authenticated");
        }
        return user;
    }

    public boolean isPlatformAdmin() {
        return role == Role.PLATFORM_ADMIN;
    }
}

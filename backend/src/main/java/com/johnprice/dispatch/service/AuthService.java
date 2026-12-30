package com.johnprice.dispatch.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.johnprice.dispatch.common.BusinessException;
import com.johnprice.dispatch.domain.AppUser;
import com.johnprice.dispatch.mapper.AppUserMapper;
import com.johnprice.dispatch.security.CurrentUser;
import com.johnprice.dispatch.security.JwtService;
import com.johnprice.dispatch.security.LoginAttemptLimiter;
import com.johnprice.dispatch.security.PasswordPolicy;
import com.johnprice.dispatch.security.TenantContext;
import io.jsonwebtoken.Claims;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final AppUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginAttemptLimiter loginLimiter;
    private final AuditService auditService;

    public AuthService(AppUserMapper userMapper, PasswordEncoder passwordEncoder,
                       JwtService jwtService, LoginAttemptLimiter loginLimiter,
                       AuditService auditService) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.loginLimiter = loginLimiter;
        this.auditService = auditService;
    }

    public record LoginResult(String token, String refreshToken, Long userId, Long tenantId,
                              String username, String displayName, String role) {
    }

    public LoginResult login(String username, String password, String clientIp) {
        String limiterKey = username + "|" + (clientIp == null ? "unknown" : clientIp);
        if (loginLimiter.isLocked(limiterKey)) {
            auditService.record(null, null, null, "LOGIN_LOCKED", "USER", username,
                    "login rejected: temporarily locked", clientIp);
            throw BusinessException.tooManyRequests(
                    "too many failed login attempts, try again later");
        }
        AppUser user = findByUsername(username);
        if (user == null || !"ACTIVE".equals(user.getStatus())
                || !passwordEncoder.matches(password, user.getPasswordHash())) {
            loginLimiter.recordFailure(limiterKey);
            auditService.record(user == null ? null : user.getTenantId(),
                    user == null ? null : user.getId(), null, "LOGIN_FAILURE",
                    "USER", username, "invalid username or password", clientIp);
            throw BusinessException.forbidden("invalid username or password");
        }
        loginLimiter.recordSuccess(limiterKey);
        auditService.record(user.getTenantId(), user.getId(), user.getRole(),
                "LOGIN_SUCCESS", "USER", username, "login ok", clientIp);
        return resultFor(user);
    }

    /** Rotates the refresh token: every refresh returns a fresh pair. */
    public LoginResult refresh(String refreshToken, String clientIp) {
        Claims claims;
        try {
            claims = jwtService.parse(refreshToken);
        } catch (RuntimeException e) {
            throw BusinessException.forbidden("invalid or expired refresh token");
        }
        if (!jwtService.isRefreshToken(claims)) {
            throw BusinessException.forbidden("not a refresh token");
        }
        AppUser user = findByUsername(claims.getSubject());
        if (user == null || !"ACTIVE".equals(user.getStatus())) {
            throw BusinessException.forbidden("account is not active");
        }
        auditService.record(user.getTenantId(), user.getId(), user.getRole(),
                "TOKEN_REFRESH", "USER", user.getUsername(), "refresh token rotated", clientIp);
        return resultFor(user);
    }

    public void changePassword(CurrentUser operator, String oldPassword,
                               String newPassword, String clientIp) {
        PasswordPolicy.validate(newPassword);
        AppUser user = findByUsername(operator.username());
        if (user == null || !passwordEncoder.matches(oldPassword, user.getPasswordHash())) {
            throw BusinessException.forbidden("current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        Long previous = TenantContext.get();
        try {
            TenantContext.set(TenantContext.PLATFORM_TENANT_ID);
            userMapper.updateById(user);
        } finally {
            TenantContext.set(previous);
        }
        auditService.record(user.getTenantId(), user.getId(), user.getRole(),
                "PASSWORD_CHANGE", "USER", user.getUsername(), "password changed", clientIp);
    }

    private LoginResult resultFor(AppUser user) {
        return new LoginResult(jwtService.issue(user), jwtService.issueRefresh(user),
                user.getId(), user.getTenantId(), user.getUsername(),
                user.getDisplayName(), user.getRole());
    }

    private AppUser findByUsername(String username) {
        // Login happens before a tenant is known: run unscoped, usernames are
        // globally unique in this design (see schema).
        Long previous = TenantContext.get();
        try {
            TenantContext.set(TenantContext.PLATFORM_TENANT_ID);
            return userMapper.selectOne(new LambdaQueryWrapper<AppUser>()
                    .eq(AppUser::getUsername, username)
                    .last("LIMIT 1"));
        } finally {
            TenantContext.set(previous);
        }
    }
}

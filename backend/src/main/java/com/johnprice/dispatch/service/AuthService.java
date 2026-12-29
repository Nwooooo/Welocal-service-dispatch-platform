package com.johnprice.dispatch.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.johnprice.dispatch.common.BusinessException;
import com.johnprice.dispatch.domain.AppUser;
import com.johnprice.dispatch.mapper.AppUserMapper;
import com.johnprice.dispatch.security.JwtService;
import com.johnprice.dispatch.security.TenantContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final AppUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(AppUserMapper userMapper, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public record LoginResult(String token, Long userId, Long tenantId,
                              String username, String displayName, String role) {
    }

    public LoginResult login(String username, String password) {
        // Login happens before a tenant is known: run unscoped, usernames are
        // globally unique in this design (see schema).
        Long previous = TenantContext.get();
        try {
            TenantContext.set(TenantContext.PLATFORM_TENANT_ID);
            AppUser user = userMapper.selectOne(new LambdaQueryWrapper<AppUser>()
                    .eq(AppUser::getUsername, username)
                    .last("LIMIT 1"));
            if (user == null || !"ACTIVE".equals(user.getStatus())
                    || !passwordEncoder.matches(password, user.getPasswordHash())) {
                throw BusinessException.forbidden("invalid username or password");
            }
            return new LoginResult(jwtService.issue(user), user.getId(), user.getTenantId(),
                    user.getUsername(), user.getDisplayName(), user.getRole());
        } finally {
            TenantContext.set(previous);
        }
    }
}

package com.johnprice.dispatch.controller;

import com.johnprice.dispatch.common.ApiResponse;
import com.johnprice.dispatch.security.CurrentUser;
import com.johnprice.dispatch.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
    }

    public record ChangePasswordRequest(@NotBlank String oldPassword,
                                        @NotBlank String newPassword) {
    }

    @PostMapping("/login")
    public ApiResponse<AuthService.LoginResult> login(@Valid @RequestBody LoginRequest request,
                                                      HttpServletRequest http) {
        return ApiResponse.ok(authService.login(
                request.username(), request.password(), clientIp(http)));
    }

    @PostMapping("/refresh")
    public ApiResponse<AuthService.LoginResult> refresh(@Valid @RequestBody RefreshRequest request,
                                                        HttpServletRequest http) {
        return ApiResponse.ok(authService.refresh(request.refreshToken(), clientIp(http)));
    }

    @PostMapping("/change-password")
    public ApiResponse<Map<String, Object>> changePassword(
            @Valid @RequestBody ChangePasswordRequest request, HttpServletRequest http) {
        authService.changePassword(CurrentUser.require(), request.oldPassword(),
                request.newPassword(), clientIp(http));
        return ApiResponse.ok(Map.of("done", true));
    }

    @GetMapping("/me")
    public ApiResponse<Map<String, Object>> me() {
        CurrentUser user = CurrentUser.require();
        return ApiResponse.ok(Map.of(
                "userId", user.userId(),
                "tenantId", user.tenantId(),
                "username", user.username(),
                "role", user.role().name()));
    }

    static String clientIp(HttpServletRequest http) {
        String forwarded = http.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return http.getRemoteAddr();
    }
}

package com.johnprice.dispatch.controller;

import com.johnprice.dispatch.common.ApiResponse;
import com.johnprice.dispatch.security.CurrentUser;
import com.johnprice.dispatch.service.DemoDataInitializer;
import com.johnprice.dispatch.common.BusinessException;
import com.johnprice.dispatch.service.NotificationService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class NotificationController {

    private final NotificationService notificationService;
    private final ObjectProvider<DemoDataInitializer> demoDataInitializer;

    public NotificationController(NotificationService notificationService,
                                  ObjectProvider<DemoDataInitializer> demoDataInitializer) {
        this.notificationService = notificationService;
        this.demoDataInitializer = demoDataInitializer;
    }

    @GetMapping("/notifications")
    public ApiResponse<?> notifications() {
        CurrentUser user = CurrentUser.require();
        return ApiResponse.ok(Map.of(
                "items", notificationService.listForUser(user.userId(), 50),
                "unread", notificationService.unreadCount(user.userId())));
    }

    @PostMapping("/notifications/read-all")
    public ApiResponse<?> readAll() {
        notificationService.markAllRead(CurrentUser.require().userId());
        return ApiResponse.ok(Map.of("done", true));
    }

    /** One-click demo reset, platform admin only. */
    @PostMapping("/admin/demo/reset")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    public ApiResponse<?> resetDemo() {
        DemoDataInitializer initializer = demoDataInitializer.getIfAvailable();
        if (initializer == null) {
            throw BusinessException.notFound("demo mode is disabled");
        }
        initializer.reset();
        return ApiResponse.ok(Map.of("done", true));
    }
}

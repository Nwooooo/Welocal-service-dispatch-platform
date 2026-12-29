package com.johnprice.dispatch.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.johnprice.dispatch.adapter.SmsGateway;
import com.johnprice.dispatch.domain.AppUser;
import com.johnprice.dispatch.domain.Notification;
import com.johnprice.dispatch.mapper.AppUserMapper;
import com.johnprice.dispatch.mapper.NotificationMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * In-app notifications are the reliable channel (persisted rows); WebSocket is
 * a best-effort push on top, SMS goes through the gateway adapter. Losing a
 * socket message never loses the notification.
 */
@Service
public class NotificationService {

    private final NotificationMapper notificationMapper;
    private final AppUserMapper userMapper;
    private final SmsGateway smsGateway;
    private final ObjectProvider<SimpMessagingTemplate> messagingTemplate;

    public NotificationService(NotificationMapper notificationMapper,
                               AppUserMapper userMapper,
                               SmsGateway smsGateway,
                               ObjectProvider<SimpMessagingTemplate> messagingTemplate) {
        this.notificationMapper = notificationMapper;
        this.userMapper = userMapper;
        this.smsGateway = smsGateway;
        this.messagingTemplate = messagingTemplate;
    }

    public void notifyUser(long tenantId, long userId, String title, String content,
                           String bizType, Long bizId, boolean alsoSms) {
        Notification notification = new Notification();
        notification.setTenantId(tenantId);
        notification.setUserId(userId);
        notification.setTitle(title);
        notification.setContent(content);
        notification.setBizType(bizType);
        notification.setBizId(bizId);
        notification.setReadFlag(false);
        notificationMapper.insert(notification);

        SimpMessagingTemplate template = messagingTemplate.getIfAvailable();
        if (template != null) {
            template.convertAndSend("/topic/tenant/" + tenantId + "/notifications",
                    Map.of("userId", userId, "title", title, "bizType", String.valueOf(bizType),
                            "bizId", bizId == null ? 0 : bizId));
        }
        if (alsoSms) {
            AppUser user = userMapper.selectById(userId);
            if (user != null && user.getPhone() != null) {
                smsGateway.send(user.getPhone(), bizType, title + "：" + content);
            }
        }
    }

    public List<Notification> listForUser(long userId, int limit) {
        return notificationMapper.selectList(new LambdaQueryWrapper<Notification>()
                .eq(Notification::getUserId, userId)
                .orderByDesc(Notification::getId)
                .last("LIMIT " + Math.max(1, Math.min(limit, 100))));
    }

    public long unreadCount(long userId) {
        return notificationMapper.selectCount(new LambdaQueryWrapper<Notification>()
                .eq(Notification::getUserId, userId)
                .eq(Notification::getReadFlag, false));
    }

    public void markAllRead(long userId) {
        Notification patch = new Notification();
        patch.setReadFlag(true);
        notificationMapper.update(patch, new LambdaQueryWrapper<Notification>()
                .eq(Notification::getUserId, userId)
                .eq(Notification::getReadFlag, false));
    }
}

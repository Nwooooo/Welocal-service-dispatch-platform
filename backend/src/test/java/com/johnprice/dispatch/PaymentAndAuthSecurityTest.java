package com.johnprice.dispatch;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.johnprice.dispatch.common.BusinessException;
import com.johnprice.dispatch.domain.AppUser;
import com.johnprice.dispatch.domain.ServiceItem;
import com.johnprice.dispatch.domain.ServiceOrder;
import com.johnprice.dispatch.mapper.AppUserMapper;
import com.johnprice.dispatch.mapper.ServiceItemMapper;
import com.johnprice.dispatch.security.CurrentUser;
import com.johnprice.dispatch.security.LoginAttemptLimiter;
import com.johnprice.dispatch.security.PasswordPolicy;
import com.johnprice.dispatch.domain.Role;
import com.johnprice.dispatch.security.TenantContext;
import com.johnprice.dispatch.service.AuthService;
import com.johnprice.dispatch.service.OrderService;
import com.johnprice.dispatch.service.PaymentService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Commercialization guards: payment callback idempotency + signature,
 * refresh-token rotation, login throttling, password policy.
 */
@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:dispatch-pay-test;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE"
})
class PaymentAndAuthSecurityTest {

    @Autowired
    private PaymentService paymentService;
    @Autowired
    private OrderService orderService;
    @Autowired
    private AuthService authService;
    @Autowired
    private AppUserMapper userMapper;
    @Autowired
    private ServiceItemMapper serviceItemMapper;

    private CurrentUser customer1;

    @BeforeEach
    void setUp() {
        TenantContext.set(TenantContext.PLATFORM_TENANT_ID);
        AppUser user = userMapper.selectOne(new LambdaQueryWrapper<AppUser>()
                .eq(AppUser::getUsername, "customer1"));
        customer1 = new CurrentUser(user.getId(), user.getTenantId(), user.getUsername(),
                Role.valueOf(user.getRole()));
        TenantContext.set(customer1.tenantId());
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private ServiceOrder newOrder() {
        ServiceItem item = serviceItemMapper.selectOne(new LambdaQueryWrapper<ServiceItem>()
                .eq(ServiceItem::getTenantId, customer1.tenantId())
                .last("LIMIT 1"));
        return orderService.create(new OrderService.CreateOrderCommand(
                null, null, item.getId(), "BEILIN", "Test address 1",
                LocalDateTime.now().plusDays(1), false, null, null),
                customer1, "pay-test-" + System.nanoTime());
    }

    @Test
    void mockPaymentCallbackIsIdempotentAndMarksOrderPaid() {
        ServiceOrder order = newOrder();
        var created = paymentService.createForOrder(order.getId(), customer1);
        String outTradeNo = created.transaction().getOutTradeNo();

        // Creating again reuses the open transaction.
        var again = paymentService.createForOrder(order.getId(), customer1);
        assertEquals(outTradeNo, again.transaction().getOutTradeNo());

        var paid = paymentService.simulateMockPay(outTradeNo, customer1);
        assertEquals("PAID", paid.getStatus());
        ServiceOrder after = orderService.getVisible(order.getId(), customer1);
        assertEquals("PAID", after.getPaymentStatus());
        assertEquals(0, after.getPaidAmount().compareTo(order.getTotalAmount()));

        // Duplicate callback: acknowledged, no state change, no exception.
        var duplicate = paymentService.simulateMockPay(outTradeNo, customer1);
        assertEquals("PAID", duplicate.getStatus());
    }

    @Test
    void forgedCallbackSignatureIsRejected() {
        ServiceOrder order = newOrder();
        var created = paymentService.createForOrder(order.getId(), customer1);
        Map<String, String> forged = Map.of(
                "outTradeNo", created.transaction().getOutTradeNo(),
                "channelTradeNo", "FORGED-1",
                "amount", created.transaction().getAmount().toPlainString(),
                "status", "SUCCESS",
                "sign", "deadbeef");
        BusinessException e = assertThrows(BusinessException.class,
                () -> paymentService.handleCallback(forged, "127.0.0.1"));
        assertEquals(403, e.getCode());
        assertEquals("UNPAID",
                orderService.getVisible(order.getId(), customer1).getPaymentStatus());
    }

    @Test
    void refreshTokenRotatesAndAccessTokenCannotRefresh() {
        AuthService.LoginResult login = authService.login("customer1", "demo1234", "127.0.0.1");
        AuthService.LoginResult refreshed = authService.refresh(login.refreshToken(), "127.0.0.1");
        assertTrue(refreshed.token() != null && !refreshed.token().isBlank());
        assertThrows(BusinessException.class,
                () -> authService.refresh(login.token(), "127.0.0.1"));
    }

    @Test
    void loginLimiterLocksAfterRepeatedFailures() {
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(3, 15, 15);
        String key = "someone|127.0.0.1";
        limiter.recordFailure(key);
        limiter.recordFailure(key);
        assertTrue(!limiter.isLocked(key));
        limiter.recordFailure(key);
        assertTrue(limiter.isLocked(key));
        limiter.recordSuccess(key);
        assertTrue(!limiter.isLocked(key));
    }

    @Test
    void passwordPolicyRequiresLengthLettersAndDigits() {
        assertThrows(BusinessException.class, () -> PasswordPolicy.validate("short1"));
        assertThrows(BusinessException.class, () -> PasswordPolicy.validate("onlyletters"));
        assertThrows(BusinessException.class, () -> PasswordPolicy.validate("12345678901"));
        PasswordPolicy.validate("good-password-2026");
    }
}

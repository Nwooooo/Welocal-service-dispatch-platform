package com.johnprice.dispatch;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.johnprice.dispatch.common.BusinessException;
import com.johnprice.dispatch.domain.AppUser;
import com.johnprice.dispatch.domain.Consumable;
import com.johnprice.dispatch.domain.OrderStatus;
import com.johnprice.dispatch.domain.Role;
import com.johnprice.dispatch.domain.ServiceItem;
import com.johnprice.dispatch.domain.ServiceOrder;
import com.johnprice.dispatch.domain.Technician;
import com.johnprice.dispatch.mapper.AppUserMapper;
import com.johnprice.dispatch.mapper.ConsumableMapper;
import com.johnprice.dispatch.mapper.ServiceItemMapper;
import com.johnprice.dispatch.mapper.TechnicianMapper;
import com.johnprice.dispatch.security.CurrentUser;
import com.johnprice.dispatch.security.TenantContext;
import com.johnprice.dispatch.service.InventoryService;
import com.johnprice.dispatch.service.OrderService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end business rules against the seeded demo data:
 * dispatch conflicts, exactly-once inventory, tenant isolation, idempotency.
 */
@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:dispatch-test;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE"
})
class DispatchFlowIntegrationTest {

    @Autowired
    private OrderService orderService;
    @Autowired
    private InventoryService inventoryService;
    @Autowired
    private AppUserMapper userMapper;
    @Autowired
    private ServiceItemMapper serviceItemMapper;
    @Autowired
    private TechnicianMapper technicianMapper;
    @Autowired
    private ConsumableMapper consumableMapper;

    private CurrentUser customer1;
    private CurrentUser dispatcher1;
    private CurrentUser dispatcher2;
    private ServiceItem dailyClean;

    @BeforeEach
    void setUp() {
        TenantContext.set(TenantContext.PLATFORM_TENANT_ID);
        customer1 = current("customer1");
        dispatcher1 = current("dispatcher1");
        dispatcher2 = current("dispatcher2");
        dailyClean = serviceItemMapper.selectOne(new LambdaQueryWrapper<ServiceItem>()
                .eq(ServiceItem::getTenantId, customer1.tenantId())
                .like(ServiceItem::getName, "Daily Cleaning")
                .last("LIMIT 1"));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private CurrentUser current(String username) {
        AppUser user = userMapper.selectOne(new LambdaQueryWrapper<AppUser>()
                .eq(AppUser::getUsername, username).last("LIMIT 1"));
        return new CurrentUser(user.getId(), user.getTenantId(), username, Role.valueOf(user.getRole()));
    }

    private ServiceOrder createOrder(LocalDateTime start, String idempotencyKey) {
        TenantContext.set(customer1.tenantId());
        return orderService.create(new OrderService.CreateOrderCommand(
                null, null, dailyClean.getId(), "BEILIN", "Test address (fictional)",
                start, false, null, "integration test"), customer1, idempotencyKey);
    }

    @Test
    void priceSnapshotUsesRegionPriceAndSurvivesLaterPriceEdits() {
        ServiceOrder order = createOrder(LocalDateTime.now().plusDays(3).withHour(9), null);
        // BEILIN region price (130) beats base price (120).
        assertEquals(0, order.getUnitPrice().compareTo(new java.math.BigDecimal("130.00")));
        assertTrue(order.getPricingDetail().contains("region price BEILIN"));

        TenantContext.set(TenantContext.PLATFORM_TENANT_ID);
        ServiceItem item = serviceItemMapper.selectById(dailyClean.getId());
        item.setBasePrice(new java.math.BigDecimal("999.00"));
        serviceItemMapper.updateById(item);
        try {
            TenantContext.set(customer1.tenantId());
            ServiceOrder reloaded = orderService.getVisible(order.getId(), customer1);
            assertEquals(0, reloaded.getTotalAmount().compareTo(new java.math.BigDecimal("130.00")),
                    "historical order must keep its frozen snapshot");
        } finally {
            TenantContext.set(TenantContext.PLATFORM_TENANT_ID);
            item.setBasePrice(new java.math.BigDecimal("120.00"));
            serviceItemMapper.updateById(item);
        }
    }

    @Test
    void idempotentCreateReturnsOriginalOrder() {
        LocalDateTime start = LocalDateTime.now().plusDays(4).withHour(9);
        ServiceOrder first = createOrder(start, "test-idem-key-1");
        ServiceOrder replay = createOrder(start, "test-idem-key-1");
        assertEquals(first.getId(), replay.getId());
        assertEquals(first.getOrderNo(), replay.getOrderNo());
    }

    @Test
    void manualAssignRejectsScheduleConflict() {
        LocalDateTime start = LocalDateTime.now().plusDays(5).withHour(9).withMinute(0);
        ServiceOrder first = createOrder(start, null);
        ServiceOrder overlapping = createOrder(start.plusMinutes(30), null);

        TenantContext.set(dispatcher1.tenantId());
        Technician tech1 = technicianOf("tech1");
        orderService.assign(first.getId(), tech1.getId(), dispatcher1);

        BusinessException e = assertThrows(BusinessException.class, () ->
                orderService.assign(overlapping.getId(), tech1.getId(), dispatcher1));
        assertEquals(409, e.getCode());
        assertTrue(e.getMessage().contains("overlapping"));
    }

    @Test
    void autoDispatchSkipsBusyTechnician() {
        // AC cleaning (APPLIANCE) has two BEILIN technicians; daily cleaning
        // has only one, so it cannot demonstrate load/conflict avoidance.
        TenantContext.set(TenantContext.PLATFORM_TENANT_ID);
        ServiceItem acClean = serviceItemMapper.selectOne(new LambdaQueryWrapper<ServiceItem>()
                .eq(ServiceItem::getTenantId, customer1.tenantId())
                .like(ServiceItem::getName, "AC Cleaning")
                .last("LIMIT 1"));
        LocalDateTime start = LocalDateTime.now().plusDays(6).withHour(9).withMinute(0);
        TenantContext.set(customer1.tenantId());
        ServiceOrder first = orderService.create(new OrderService.CreateOrderCommand(
                null, null, acClean.getId(), "BEILIN", "Test address (fictional)",
                start, false, null, "integration test"), customer1, null);
        ServiceOrder second = orderService.create(new OrderService.CreateOrderCommand(
                null, null, acClean.getId(), "BEILIN", "Test address (fictional)",
                start.plusMinutes(30), false, null, "integration test"), customer1, null);

        TenantContext.set(dispatcher1.tenantId());
        ServiceOrder dispatchedFirst = orderService.autoDispatch(first.getId(), dispatcher1);
        ServiceOrder dispatchedSecond = orderService.autoDispatch(second.getId(), dispatcher1);
        assertEquals(OrderStatus.ASSIGNED.name(), dispatchedSecond.getStatus());
        assertTrue(!dispatchedFirst.getTechnicianId().equals(dispatchedSecond.getTechnicianId()),
                "overlapping orders must not land on the same technician");
    }

    @Test
    void inventoryDeductsExactlyOnceAndRestoresOnCancel() {
        LocalDateTime start = LocalDateTime.now().plusDays(7).withHour(9).withMinute(0);
        ServiceOrder order = createOrder(start, null);

        TenantContext.set(TenantContext.PLATFORM_TENANT_ID);
        Consumable detergentBefore = consumableNamed("Detergent");

        TenantContext.set(dispatcher1.tenantId());
        ServiceOrder dispatched = orderService.autoDispatch(order.getId(), dispatcher1);
        CurrentUser technician = technicianUser(dispatched.getTechnicianId());
        TenantContext.set(technician.tenantId());
        orderService.technicianAction(order.getId(), "ACCEPT", null, technician);
        orderService.technicianAction(order.getId(), "DEPART", null, technician);
        orderService.technicianAction(order.getId(), "ARRIVE", null, technician);
        ServiceOrder inService = orderService.technicianAction(order.getId(), "START", null, technician);
        assertEquals(OrderStatus.IN_SERVICE.name(), inService.getStatus());

        // Retried deduction must be a no-op.
        inventoryService.deductForOrder(inService);
        inventoryService.deductForOrder(inService);

        TenantContext.set(TenantContext.PLATFORM_TENANT_ID);
        Consumable detergentAfterDeduct = consumableNamed("Detergent");
        assertEquals(detergentBefore.getStockQty() - 1, detergentAfterDeduct.getStockQty(),
                "detergent deducted exactly once despite retries");

        // Exception path restores stock exactly once.
        TenantContext.set(technician.tenantId());
        orderService.technicianAction(order.getId(), "EXCEPTION", "customer not home", technician);
        TenantContext.set(TenantContext.PLATFORM_TENANT_ID);
        Consumable detergentAfterRestore = consumableNamed("Detergent");
        assertEquals(detergentBefore.getStockQty(), detergentAfterRestore.getStockQty());
    }

    @Test
    void tenantIsolationHidesOtherTenantsOrders() {
        ServiceOrder order = createOrder(LocalDateTime.now().plusDays(8).withHour(9), null);

        // Dispatcher of tenant 2 must not see tenant 1's order, by id or by list.
        TenantContext.set(dispatcher2.tenantId());
        BusinessException e = assertThrows(BusinessException.class, () ->
                orderService.getVisible(order.getId(), dispatcher2));
        assertEquals(404, e.getCode());

        List<ServiceOrder> tenant2Orders = orderService.list(dispatcher2, null, null);
        assertTrue(tenant2Orders.stream().allMatch(o -> o.getTenantId() == dispatcher2.tenantId()));
        assertTrue(tenant2Orders.stream().noneMatch(o -> o.getId().equals(order.getId())));
    }

    @Test
    void illegalTransitionThroughServiceIsRejected() {
        ServiceOrder order = createOrder(LocalDateTime.now().plusDays(9).withHour(9), null);
        TenantContext.set(customer1.tenantId());
        // Confirming an order that was never dispatched/served is illegal.
        BusinessException e = assertThrows(BusinessException.class, () ->
                orderService.confirm(order.getId(), 5, "too early", customer1));
        assertEquals(409, e.getCode());
    }

    private Technician technicianOf(String username) {
        TenantContext.set(TenantContext.PLATFORM_TENANT_ID);
        AppUser user = userMapper.selectOne(new LambdaQueryWrapper<AppUser>()
                .eq(AppUser::getUsername, username).last("LIMIT 1"));
        Technician technician = technicianMapper.selectOne(new LambdaQueryWrapper<Technician>()
                .eq(Technician::getUserId, user.getId()).last("LIMIT 1"));
        TenantContext.set(dispatcher1.tenantId());
        return technician;
    }

    private CurrentUser technicianUser(Long technicianId) {
        TenantContext.set(TenantContext.PLATFORM_TENANT_ID);
        Technician technician = technicianMapper.selectById(technicianId);
        AppUser user = userMapper.selectById(technician.getUserId());
        return new CurrentUser(user.getId(), user.getTenantId(), user.getUsername(), Role.TECHNICIAN);
    }

    private Consumable consumableNamed(String fragment) {
        return consumableMapper.selectOne(new LambdaQueryWrapper<Consumable>()
                .like(Consumable::getName, fragment)
                .eq(Consumable::getTenantId, customer1.tenantId())
                .last("LIMIT 1"));
    }
}

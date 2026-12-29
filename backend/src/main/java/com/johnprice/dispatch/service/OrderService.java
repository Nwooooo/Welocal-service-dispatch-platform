package com.johnprice.dispatch.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.johnprice.dispatch.common.BusinessException;
import com.johnprice.dispatch.domain.AppUser;
import com.johnprice.dispatch.domain.IdempotencyRecord;
import com.johnprice.dispatch.domain.OrderStatus;
import com.johnprice.dispatch.domain.OrderStatusLog;
import com.johnprice.dispatch.domain.Role;
import com.johnprice.dispatch.domain.ServiceItem;
import com.johnprice.dispatch.domain.ServiceOrder;
import com.johnprice.dispatch.domain.Technician;
import com.johnprice.dispatch.mapper.AppUserMapper;
import com.johnprice.dispatch.mapper.IdempotencyRecordMapper;
import com.johnprice.dispatch.mapper.OrderStatusLogMapper;
import com.johnprice.dispatch.mapper.ServiceItemMapper;
import com.johnprice.dispatch.mapper.ServiceOrderMapper;
import com.johnprice.dispatch.mapper.TechnicianMapper;
import com.johnprice.dispatch.security.CurrentUser;
import com.johnprice.dispatch.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Order lifecycle orchestration. Every public method is one business action:
 * permission check -> state-machine guard -> mutation with optimistic lock ->
 * audit log -> notification. Controllers stay thin.
 */
@Service
public class OrderService {

    private final ServiceOrderMapper orderMapper;
    private final OrderStatusLogMapper logMapper;
    private final ServiceItemMapper serviceItemMapper;
    private final TechnicianMapper technicianMapper;
    private final AppUserMapper userMapper;
    private final IdempotencyRecordMapper idempotencyMapper;
    private final OrderStateMachine stateMachine;
    private final PricingService pricingService;
    private final DispatchService dispatchService;
    private final InventoryService inventoryService;
    private final NotificationService notificationService;

    public OrderService(ServiceOrderMapper orderMapper,
                        OrderStatusLogMapper logMapper,
                        ServiceItemMapper serviceItemMapper,
                        TechnicianMapper technicianMapper,
                        AppUserMapper userMapper,
                        IdempotencyRecordMapper idempotencyMapper,
                        OrderStateMachine stateMachine,
                        PricingService pricingService,
                        DispatchService dispatchService,
                        InventoryService inventoryService,
                        NotificationService notificationService) {
        this.orderMapper = orderMapper;
        this.logMapper = logMapper;
        this.serviceItemMapper = serviceItemMapper;
        this.technicianMapper = technicianMapper;
        this.userMapper = userMapper;
        this.idempotencyMapper = idempotencyMapper;
        this.stateMachine = stateMachine;
        this.pricingService = pricingService;
        this.dispatchService = dispatchService;
        this.inventoryService = inventoryService;
        this.notificationService = notificationService;
    }

    public record CreateOrderCommand(Long tenantId, Long customerId, Long serviceItemId,
                                     String regionCode, String address,
                                     LocalDateTime scheduledStart, boolean urgent,
                                     String couponCode, String remark) {
    }

    /**
     * Create an order with a frozen price snapshot. Replaying the same
     * Idempotency-Key returns the original order instead of creating a twin —
     * the unique constraint on (tenant, key, endpoint) is the hard guard.
     */
    @Transactional
    public ServiceOrder create(CreateOrderCommand cmd, CurrentUser operator, String idempotencyKey) {
        long tenantId = resolveTenant(cmd.tenantId(), operator);
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            IdempotencyRecord existing = idempotencyMapper.selectOne(
                    new LambdaQueryWrapper<IdempotencyRecord>()
                            .eq(IdempotencyRecord::getTenantId, tenantId)
                            .eq(IdempotencyRecord::getIdemKey, idempotencyKey)
                            .eq(IdempotencyRecord::getEndpoint, "POST /api/orders")
                            .last("LIMIT 1"));
            if (existing != null && existing.getResourceId() != null) {
                ServiceOrder original = orderMapper.selectById(existing.getResourceId());
                if (original != null) {
                    return original;
                }
            }
        }

        ServiceItem item = serviceItemMapper.selectById(cmd.serviceItemId());
        if (item == null || !item.getTenantId().equals(tenantId)) {
            throw BusinessException.notFound("service item not found: " + cmd.serviceItemId());
        }
        if (!"ON_SALE".equals(item.getStatus())) {
            throw BusinessException.conflict("service item is not on sale: " + item.getName());
        }
        long customerId = operator.role() == Role.CUSTOMER ? operator.userId()
                : requireCustomer(cmd.customerId(), tenantId);

        PricingService.PriceSnapshot price = pricingService.quote(
                item, cmd.regionCode(), cmd.urgent(), cmd.couponCode());

        ServiceOrder order = new ServiceOrder();
        order.setTenantId(tenantId);
        order.setOrderNo(generateOrderNo());
        order.setCustomerId(customerId);
        order.setServiceItemId(item.getId());
        order.setServiceName(item.getName());
        order.setRegionCode(cmd.regionCode());
        order.setAddress(cmd.address());
        order.setScheduledStart(cmd.scheduledStart());
        order.setScheduledEnd(cmd.scheduledStart().plusMinutes(item.getDurationMinutes()));
        order.setUrgent(cmd.urgent());
        order.setStatus(OrderStatus.PENDING_DISPATCH.name());
        order.setUnitPrice(price.unitPrice());
        order.setUrgentFee(price.urgentFee());
        order.setDiscountAmount(price.discountAmount());
        order.setTotalAmount(price.totalAmount());
        order.setPricingDetail(price.pricingDetail());
        order.setCouponCode(cmd.couponCode());
        order.setRemark(cmd.remark());
        order.setVersion(0);
        orderMapper.insert(order);

        inventoryService.planForOrder(order);
        writeLog(order, null, OrderStatus.PENDING_DISPATCH, operator, "order created");

        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            IdempotencyRecord record = new IdempotencyRecord();
            record.setTenantId(tenantId);
            record.setIdemKey(idempotencyKey);
            record.setEndpoint("POST /api/orders");
            record.setResourceId(order.getId());
            idempotencyMapper.insert(record);
        }
        return order;
    }

    public List<ServiceOrder> list(CurrentUser operator, String status, Long tenantIdFilter) {
        LambdaQueryWrapper<ServiceOrder> query = new LambdaQueryWrapper<ServiceOrder>()
                .orderByDesc(ServiceOrder::getScheduledStart)
                .last("LIMIT 200");
        if (status != null && !status.isBlank()) {
            query.eq(ServiceOrder::getStatus, status);
        }
        switch (operator.role()) {
            case CUSTOMER -> query.eq(ServiceOrder::getCustomerId, operator.userId());
            case TECHNICIAN -> {
                Technician me = technicianOf(operator);
                query.eq(ServiceOrder::getTechnicianId, me == null ? -1L : me.getId());
            }
            case PLATFORM_ADMIN -> {
                if (tenantIdFilter != null) {
                    query.eq(ServiceOrder::getTenantId, tenantIdFilter);
                }
            }
            default -> {
                // Merchant admin / dispatcher: tenant interceptor scopes the query.
            }
        }
        return orderMapper.selectList(query);
    }

    public ServiceOrder getVisible(long orderId, CurrentUser operator) {
        ServiceOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            throw BusinessException.notFound("order not found: " + orderId);
        }
        boolean visible = switch (operator.role()) {
            case PLATFORM_ADMIN -> true;
            case MERCHANT_ADMIN, DISPATCHER -> order.getTenantId() == operator.tenantId();
            case CUSTOMER -> order.getCustomerId() == operator.userId();
            case TECHNICIAN -> {
                Technician me = technicianOf(operator);
                yield me != null && me.getId().equals(order.getTechnicianId());
            }
        };
        if (!visible) {
            // 404 rather than 403: do not leak existence across tenants/owners.
            throw BusinessException.notFound("order not found: " + orderId);
        }
        return order;
    }

    public List<OrderStatusLog> timeline(long orderId, CurrentUser operator) {
        getVisible(orderId, operator);
        return logMapper.selectList(new LambdaQueryWrapper<OrderStatusLog>()
                .eq(OrderStatusLog::getOrderId, orderId)
                .orderByAsc(OrderStatusLog::getId));
    }

    @Transactional
    public ServiceOrder autoDispatch(long orderId, CurrentUser operator) {
        requireDispatchRole(operator);
        ServiceOrder order = getVisible(orderId, operator);
        Technician best = dispatchService.pickBest(order);
        return assignInternal(order, best, operator, "auto dispatch: region/skill/schedule/load rules");
    }

    @Transactional
    public ServiceOrder assign(long orderId, long technicianId, CurrentUser operator) {
        requireDispatchRole(operator);
        ServiceOrder order = getVisible(orderId, operator);
        Technician technician = technicianMapper.selectById(technicianId);
        if (technician == null || !technician.getTenantId().equals(order.getTenantId())) {
            throw BusinessException.notFound("technician not found: " + technicianId);
        }
        dispatchService.assertNoConflict(technicianId, order);
        return assignInternal(order, technician, operator, "manual assignment by dispatcher");
    }

    private ServiceOrder assignInternal(ServiceOrder order, Technician technician,
                                        CurrentUser operator, String reason) {
        OrderStatus from = OrderStatus.valueOf(order.getStatus());
        stateMachine.assertTransition(from, OrderStatus.ASSIGNED);
        order.setTechnicianId(technician.getId());
        order.setStatus(OrderStatus.ASSIGNED.name());
        updateWithOptimisticLock(order);
        writeLog(order, from, OrderStatus.ASSIGNED, operator,
                reason + " -> technician " + technician.getId());
        notificationService.notifyUser(order.getTenantId(), technician.getUserId(),
                "New assignment", "Order " + order.getOrderNo() + " (" + order.getServiceName()
                        + ") at " + order.getScheduledStart(),
                "ORDER_ASSIGNED", order.getId(), true);
        notificationService.notifyUser(order.getTenantId(), order.getCustomerId(),
                "Technician assigned", "Order " + order.getOrderNo() + " has a technician assigned.",
                "ORDER_ASSIGNED", order.getId(), false);
        return order;
    }

    /** Technician fulfilment steps: ACCEPT / DEPART / ARRIVE / START / COMPLETE / EXCEPTION. */
    @Transactional
    public ServiceOrder technicianAction(long orderId, String action, String reason, CurrentUser operator) {
        ServiceOrder order = getVisible(orderId, operator);
        if (operator.role() == Role.TECHNICIAN) {
            Technician me = technicianOf(operator);
            if (me == null || !me.getId().equals(order.getTechnicianId())) {
                throw BusinessException.forbidden("order is not assigned to you");
            }
        } else if (operator.role() != Role.PLATFORM_ADMIN) {
            throw BusinessException.forbidden("only the assigned technician can perform fulfilment steps");
        }

        OrderStatus from = OrderStatus.valueOf(order.getStatus());
        OrderStatus to = switch (action) {
            case "ACCEPT" -> OrderStatus.ACCEPTED;
            case "DEPART" -> OrderStatus.EN_ROUTE;
            case "ARRIVE" -> OrderStatus.ARRIVED;
            case "START" -> OrderStatus.IN_SERVICE;
            case "COMPLETE" -> OrderStatus.COMPLETED;
            case "EXCEPTION" -> OrderStatus.EXCEPTION;
            default -> throw BusinessException.badRequest("unknown action: " + action);
        };
        stateMachine.assertTransition(from, to);

        if (to == OrderStatus.IN_SERVICE) {
            inventoryService.deductForOrder(order);
        }
        if (to == OrderStatus.EXCEPTION) {
            inventoryService.restoreForOrder(order);
            order.setTechnicianId(null);
        }
        order.setStatus(to.name());
        updateWithOptimisticLock(order);
        writeLog(order, from, to, operator, reason);
        notificationService.notifyUser(order.getTenantId(), order.getCustomerId(),
                "Order update", "Order " + order.getOrderNo() + " is now " + to + ".",
                "ORDER_STATUS", order.getId(), to == OrderStatus.EXCEPTION);
        return order;
    }

    @Transactional
    public ServiceOrder cancel(long orderId, String reason, CurrentUser operator) {
        ServiceOrder order = getVisible(orderId, operator);
        if (operator.role() == Role.TECHNICIAN) {
            throw BusinessException.forbidden("technicians report EXCEPTION instead of cancelling");
        }
        OrderStatus from = OrderStatus.valueOf(order.getStatus());
        stateMachine.assertTransition(from, OrderStatus.CANCELLED);
        inventoryService.restoreForOrder(order);
        order.setStatus(OrderStatus.CANCELLED.name());
        updateWithOptimisticLock(order);
        writeLog(order, from, OrderStatus.CANCELLED, operator, reason);
        notificationService.notifyUser(order.getTenantId(), order.getCustomerId(),
                "Order cancelled", "Order " + order.getOrderNo() + " was cancelled.",
                "ORDER_CANCELLED", order.getId(), true);
        return order;
    }

    @Transactional
    public ServiceOrder reschedule(long orderId, LocalDateTime newStart, CurrentUser operator) {
        ServiceOrder order = getVisible(orderId, operator);
        OrderStatus status = OrderStatus.valueOf(order.getStatus());
        if (status != OrderStatus.PENDING_DISPATCH && status != OrderStatus.ASSIGNED
                && status != OrderStatus.ACCEPTED) {
            throw BusinessException.conflict("order in status " + status + " cannot be rescheduled");
        }
        Duration duration = Duration.between(order.getScheduledStart(), order.getScheduledEnd());
        LocalDateTime oldStart = order.getScheduledStart();
        order.setScheduledStart(newStart);
        order.setScheduledEnd(newStart.plus(duration));
        if (order.getTechnicianId() != null) {
            dispatchService.assertNoConflict(order.getTechnicianId(), order);
        }
        updateWithOptimisticLock(order);
        writeLog(order, status, status, operator,
                "rescheduled " + oldStart + " -> " + newStart);
        notificationService.notifyUser(order.getTenantId(), order.getCustomerId(),
                "Order rescheduled", "Order " + order.getOrderNo() + " moved to " + newStart + ".",
                "ORDER_RESCHEDULED", order.getId(), false);
        return order;
    }

    @Transactional
    public ServiceOrder confirm(long orderId, Integer rating, String comment, CurrentUser operator) {
        ServiceOrder order = getVisible(orderId, operator);
        if (operator.role() == Role.CUSTOMER && order.getCustomerId() != operator.userId()) {
            throw BusinessException.forbidden("not your order");
        }
        if (rating != null && (rating < 1 || rating > 5)) {
            throw BusinessException.badRequest("rating must be between 1 and 5");
        }
        OrderStatus from = OrderStatus.valueOf(order.getStatus());
        stateMachine.assertTransition(from, OrderStatus.CONFIRMED);
        order.setStatus(OrderStatus.CONFIRMED.name());
        order.setRating(rating);
        order.setRatingComment(comment);
        updateWithOptimisticLock(order);
        writeLog(order, from, OrderStatus.CONFIRMED, operator,
                rating == null ? "customer confirmed" : "customer confirmed, rating " + rating);
        return order;
    }

    // ---- helpers -----------------------------------------------------------

    private void updateWithOptimisticLock(ServiceOrder order) {
        order.setUpdatedAt(LocalDateTime.now());
        int updated = orderMapper.updateById(order);
        if (updated == 0) {
            throw BusinessException.conflict(
                    "order was modified concurrently, please refresh and retry: " + order.getOrderNo());
        }
    }

    private void writeLog(ServiceOrder order, OrderStatus from, OrderStatus to,
                          CurrentUser operator, String reason) {
        OrderStatusLog log = new OrderStatusLog();
        log.setTenantId(order.getTenantId());
        log.setOrderId(order.getId());
        log.setFromStatus(from == null ? null : from.name());
        log.setToStatus(to.name());
        log.setOperatorId(operator.userId());
        log.setOperatorRole(operator.role().name());
        log.setReason(reason);
        logMapper.insert(log);
    }

    private Technician technicianOf(CurrentUser operator) {
        return technicianMapper.selectOne(new LambdaQueryWrapper<Technician>()
                .eq(Technician::getUserId, operator.userId())
                .last("LIMIT 1"));
    }

    private void requireDispatchRole(CurrentUser operator) {
        if (operator.role() != Role.DISPATCHER && operator.role() != Role.MERCHANT_ADMIN
                && operator.role() != Role.PLATFORM_ADMIN) {
            throw BusinessException.forbidden("only dispatcher / merchant admin can dispatch");
        }
    }

    private long resolveTenant(Long requestedTenantId, CurrentUser operator) {
        if (operator.isPlatformAdmin()) {
            if (requestedTenantId == null) {
                throw BusinessException.badRequest("platform admin must specify tenantId");
            }
            return requestedTenantId;
        }
        return operator.tenantId();
    }

    private long requireCustomer(Long customerId, long tenantId) {
        if (customerId == null) {
            throw BusinessException.badRequest("customerId is required");
        }
        // Tenant interceptor is scoped to the operator; verify ownership explicitly
        // so platform-admin creation for another tenant is also checked.
        Long previous = TenantContext.get();
        try {
            TenantContext.set(TenantContext.PLATFORM_TENANT_ID);
            AppUser customer = userMapper.selectById(customerId);
            if (customer == null || customer.getTenantId() != tenantId
                    || !Role.CUSTOMER.name().equals(customer.getRole())) {
                throw BusinessException.badRequest("customer not found in tenant: " + customerId);
            }
            return customerId;
        } finally {
            TenantContext.set(previous);
        }
    }

    private String generateOrderNo() {
        return "SO" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + ThreadLocalRandom.current().nextInt(1000, 10000);
    }
}

package com.johnprice.dispatch.controller;

import com.johnprice.dispatch.common.ApiResponse;
import com.johnprice.dispatch.domain.OrderStatusLog;
import com.johnprice.dispatch.domain.ServiceOrder;
import com.johnprice.dispatch.security.CurrentUser;
import com.johnprice.dispatch.service.DispatchService;
import com.johnprice.dispatch.service.InventoryService;
import com.johnprice.dispatch.service.OrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;
    private final DispatchService dispatchService;
    private final InventoryService inventoryService;

    public OrderController(OrderService orderService, DispatchService dispatchService,
                           InventoryService inventoryService) {
        this.orderService = orderService;
        this.dispatchService = dispatchService;
        this.inventoryService = inventoryService;
    }

    public record CreateOrderRequest(Long tenantId, Long customerId,
                                     @NotNull Long serviceItemId,
                                     @NotBlank String regionCode,
                                     @NotBlank String address,
                                     @NotNull LocalDateTime scheduledStart,
                                     boolean urgent, String couponCode, String remark) {
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('CUSTOMER','DISPATCHER','MERCHANT_ADMIN','PLATFORM_ADMIN')")
    public ApiResponse<ServiceOrder> create(
            @Valid @RequestBody CreateOrderRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ApiResponse.ok(orderService.create(new OrderService.CreateOrderCommand(
                request.tenantId(), request.customerId(), request.serviceItemId(),
                request.regionCode(), request.address(), request.scheduledStart(),
                request.urgent(), request.couponCode(), request.remark()),
                CurrentUser.require(), idempotencyKey));
    }

    @GetMapping
    public ApiResponse<List<ServiceOrder>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long tenantId) {
        return ApiResponse.ok(orderService.list(CurrentUser.require(), status, tenantId));
    }

    @GetMapping("/{id}")
    public ApiResponse<ServiceOrder> detail(@PathVariable long id) {
        return ApiResponse.ok(orderService.getVisible(id, CurrentUser.require()));
    }

    @GetMapping("/{id}/timeline")
    public ApiResponse<List<OrderStatusLog>> timeline(@PathVariable long id) {
        return ApiResponse.ok(orderService.timeline(id, CurrentUser.require()));
    }

    @GetMapping("/{id}/consumables")
    public ApiResponse<?> consumables(@PathVariable long id) {
        orderService.getVisible(id, CurrentUser.require());
        return ApiResponse.ok(inventoryService.linesOf(id));
    }

    @GetMapping("/{id}/candidates")
    @PreAuthorize("hasAnyRole('DISPATCHER','MERCHANT_ADMIN','PLATFORM_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> candidates(@PathVariable long id) {
        ServiceOrder order = orderService.getVisible(id, CurrentUser.require());
        return ApiResponse.ok(dispatchService.candidatesFor(order).stream()
                .map(c -> Map.<String, Object>of(
                        "technicianId", c.technician().getId(),
                        "regionCode", c.technician().getRegionCode(),
                        "rating", c.technician().getRating(),
                        "activeLoad", c.activeLoad()))
                .toList());
    }

    @PostMapping("/{id}/auto-dispatch")
    @PreAuthorize("hasAnyRole('DISPATCHER','MERCHANT_ADMIN','PLATFORM_ADMIN')")
    public ApiResponse<ServiceOrder> autoDispatch(@PathVariable long id) {
        return ApiResponse.ok(orderService.autoDispatch(id, CurrentUser.require()));
    }

    public record AssignRequest(@NotNull Long technicianId) {
    }

    @PostMapping("/{id}/assign")
    @PreAuthorize("hasAnyRole('DISPATCHER','MERCHANT_ADMIN','PLATFORM_ADMIN')")
    public ApiResponse<ServiceOrder> assign(@PathVariable long id,
                                            @Valid @RequestBody AssignRequest request) {
        return ApiResponse.ok(orderService.assign(id, request.technicianId(), CurrentUser.require()));
    }

    public record ActionRequest(@NotBlank String action, String reason) {
    }

    /** ACCEPT / DEPART / ARRIVE / START / COMPLETE / EXCEPTION */
    @PostMapping("/{id}/actions")
    @PreAuthorize("hasAnyRole('TECHNICIAN','PLATFORM_ADMIN')")
    public ApiResponse<ServiceOrder> action(@PathVariable long id,
                                            @Valid @RequestBody ActionRequest request) {
        return ApiResponse.ok(orderService.technicianAction(
                id, request.action(), request.reason(), CurrentUser.require()));
    }

    public record CancelRequest(String reason) {
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('CUSTOMER','DISPATCHER','MERCHANT_ADMIN','PLATFORM_ADMIN')")
    public ApiResponse<ServiceOrder> cancel(@PathVariable long id,
                                            @RequestBody(required = false) CancelRequest request) {
        return ApiResponse.ok(orderService.cancel(
                id, request == null ? null : request.reason(), CurrentUser.require()));
    }

    public record RescheduleRequest(@NotNull LocalDateTime scheduledStart) {
    }

    @PostMapping("/{id}/reschedule")
    @PreAuthorize("hasAnyRole('CUSTOMER','DISPATCHER','MERCHANT_ADMIN','PLATFORM_ADMIN')")
    public ApiResponse<ServiceOrder> reschedule(@PathVariable long id,
                                                @Valid @RequestBody RescheduleRequest request) {
        return ApiResponse.ok(orderService.reschedule(id, request.scheduledStart(), CurrentUser.require()));
    }

    public record ConfirmRequest(Integer rating, String comment) {
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAnyRole('CUSTOMER','PLATFORM_ADMIN')")
    public ApiResponse<ServiceOrder> confirm(@PathVariable long id,
                                             @RequestBody(required = false) ConfirmRequest request) {
        return ApiResponse.ok(orderService.confirm(id,
                request == null ? null : request.rating(),
                request == null ? null : request.comment(),
                CurrentUser.require()));
    }
}

package com.johnprice.dispatch.controller;

import com.johnprice.dispatch.common.ApiResponse;
import com.johnprice.dispatch.security.CurrentUser;
import com.johnprice.dispatch.service.CatalogService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/catalog")
public class CatalogController {

    private final CatalogService catalogService;

    public CatalogController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping("/tenants")
    public ApiResponse<?> tenants() {
        return ApiResponse.ok(catalogService.tenants(CurrentUser.require()));
    }

    @GetMapping("/categories")
    public ApiResponse<?> categories() {
        return ApiResponse.ok(catalogService.categories());
    }

    @GetMapping("/services")
    public ApiResponse<?> services() {
        return ApiResponse.ok(catalogService.serviceItems());
    }

    @GetMapping("/region-prices")
    public ApiResponse<?> regionPrices() {
        return ApiResponse.ok(catalogService.regionPrices());
    }

    @GetMapping("/technicians")
    public ApiResponse<?> technicians() {
        return ApiResponse.ok(catalogService.technicians());
    }

    @GetMapping("/customers")
    @PreAuthorize("hasAnyRole('DISPATCHER','MERCHANT_ADMIN','PLATFORM_ADMIN')")
    public ApiResponse<?> customers() {
        return ApiResponse.ok(catalogService.customers());
    }

    @GetMapping("/consumables")
    public ApiResponse<?> consumables() {
        return ApiResponse.ok(catalogService.consumables());
    }

    public record CreateServiceRequest(@NotNull Long categoryId, @NotBlank String name,
                                       @NotBlank String skillCode, @NotNull BigDecimal basePrice,
                                       int durationMinutes) {
    }

    @PostMapping("/services")
    @PreAuthorize("hasRole('MERCHANT_ADMIN')")
    public ApiResponse<?> createService(@Valid @RequestBody CreateServiceRequest request) {
        return ApiResponse.ok(catalogService.createServiceItem(CurrentUser.require(),
                request.categoryId(), request.name(), request.skillCode(),
                request.basePrice(), request.durationMinutes() <= 0 ? 60 : request.durationMinutes()));
    }

    public record RegionPriceRequest(@NotNull Long serviceItemId, @NotBlank String regionCode,
                                     @NotNull BigDecimal price) {
    }

    @PutMapping("/region-prices")
    @PreAuthorize("hasRole('MERCHANT_ADMIN')")
    public ApiResponse<?> upsertRegionPrice(@Valid @RequestBody RegionPriceRequest request) {
        return ApiResponse.ok(catalogService.upsertRegionPrice(CurrentUser.require(),
                request.serviceItemId(), request.regionCode(), request.price()));
    }
}

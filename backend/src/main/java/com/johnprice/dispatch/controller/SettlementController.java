package com.johnprice.dispatch.controller;

import com.johnprice.dispatch.common.ApiResponse;
import com.johnprice.dispatch.security.CurrentUser;
import com.johnprice.dispatch.service.SettlementService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Map;

@RestController
@RequestMapping("/api/settlements")
@PreAuthorize("hasAnyRole('MERCHANT_ADMIN','PLATFORM_ADMIN','DISPATCHER')")
public class SettlementController {

    private final SettlementService settlementService;

    public SettlementController(SettlementService settlementService) {
        this.settlementService = settlementService;
    }

    public record GenerateRequest(@NotNull LocalDateTime periodStart,
                                  @NotNull LocalDateTime periodEnd,
                                  Long tenantId) {
    }

    @PostMapping("/generate")
    @PreAuthorize("hasAnyRole('MERCHANT_ADMIN','PLATFORM_ADMIN')")
    public ApiResponse<?> generate(@Valid @RequestBody GenerateRequest request) {
        return ApiResponse.ok(settlementService.generate(CurrentUser.require(),
                request.periodStart(), request.periodEnd(), request.tenantId()));
    }

    @GetMapping
    public ApiResponse<?> statements() {
        return ApiResponse.ok(settlementService.statements());
    }

    @GetMapping("/{id}")
    public ApiResponse<?> detail(@PathVariable long id) {
        return ApiResponse.ok(Map.of(
                "lines", settlementService.lines(id),
                "technicianIncome", settlementService.technicianIncome(id)));
    }

    @GetMapping("/{id}/export")
    public ResponseEntity<byte[]> export(@PathVariable long id) {
        byte[] excel = settlementService.exportExcel(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"settlement-" + id + ".xlsx\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(excel);
    }
}

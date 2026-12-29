package com.johnprice.dispatch.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.johnprice.dispatch.common.BusinessException;
import com.johnprice.dispatch.domain.OrderStatus;
import com.johnprice.dispatch.domain.Role;
import com.johnprice.dispatch.domain.ServiceOrder;
import com.johnprice.dispatch.domain.SettlementLine;
import com.johnprice.dispatch.domain.SettlementStatement;
import com.johnprice.dispatch.mapper.ServiceOrderMapper;
import com.johnprice.dispatch.mapper.SettlementLineMapper;
import com.johnprice.dispatch.mapper.SettlementStatementMapper;
import com.johnprice.dispatch.security.CurrentUser;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Merchant settlement from frozen order snapshots.
 *
 * <p>Only CONFIRMED orders settle. Amounts come from the price snapshot on
 * each order, never from today's catalogue, so a statement can be regenerated
 * and audited line by line. Platform fee and technician income split the
 * gross; the technician share is the remainder so rounding never loses cents.
 */
@Service
public class SettlementService {

    private final ServiceOrderMapper orderMapper;
    private final SettlementStatementMapper statementMapper;
    private final SettlementLineMapper lineMapper;
    private final BigDecimal platformFeeRate;

    public SettlementService(ServiceOrderMapper orderMapper,
                             SettlementStatementMapper statementMapper,
                             SettlementLineMapper lineMapper,
                             @Value("${app.platform-fee-rate:0.10}") BigDecimal platformFeeRate) {
        this.orderMapper = orderMapper;
        this.statementMapper = statementMapper;
        this.lineMapper = lineMapper;
        this.platformFeeRate = platformFeeRate;
    }

    @Transactional
    public SettlementStatement generate(CurrentUser operator, LocalDateTime periodStart,
                                        LocalDateTime periodEnd, Long tenantIdFilter) {
        if (operator.role() != Role.MERCHANT_ADMIN && operator.role() != Role.PLATFORM_ADMIN) {
            throw BusinessException.forbidden("only merchant admin / platform admin can settle");
        }
        long tenantId = operator.isPlatformAdmin()
                ? requireTenant(tenantIdFilter) : operator.tenantId();

        List<ServiceOrder> orders = orderMapper.selectList(new LambdaQueryWrapper<ServiceOrder>()
                .eq(ServiceOrder::getTenantId, tenantId)
                .eq(ServiceOrder::getStatus, OrderStatus.CONFIRMED.name())
                .ge(ServiceOrder::getScheduledStart, periodStart)
                .lt(ServiceOrder::getScheduledStart, periodEnd)
                .orderByAsc(ServiceOrder::getScheduledStart));

        SettlementStatement statement = new SettlementStatement();
        statement.setTenantId(tenantId);
        statement.setPeriodStart(periodStart);
        statement.setPeriodEnd(periodEnd);
        statement.setOrderCount(orders.size());
        statement.setGrossAmount(BigDecimal.ZERO);
        statement.setPlatformFee(BigDecimal.ZERO);
        statement.setTechnicianIncome(BigDecimal.ZERO);
        statement.setStatus("GENERATED");
        statementMapper.insert(statement);

        BigDecimal gross = BigDecimal.ZERO;
        BigDecimal fee = BigDecimal.ZERO;
        BigDecimal income = BigDecimal.ZERO;
        for (ServiceOrder order : orders) {
            BigDecimal orderFee = order.getTotalAmount().multiply(platformFeeRate)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal orderIncome = order.getTotalAmount().subtract(orderFee);
            SettlementLine line = new SettlementLine();
            line.setTenantId(tenantId);
            line.setStatementId(statement.getId());
            line.setOrderId(order.getId());
            line.setOrderNo(order.getOrderNo());
            line.setTechnicianId(order.getTechnicianId());
            line.setGrossAmount(order.getTotalAmount());
            line.setPlatformFee(orderFee);
            line.setTechnicianIncome(orderIncome);
            lineMapper.insert(line);
            gross = gross.add(order.getTotalAmount());
            fee = fee.add(orderFee);
            income = income.add(orderIncome);
        }
        statement.setGrossAmount(gross);
        statement.setPlatformFee(fee);
        statement.setTechnicianIncome(income);
        statementMapper.updateById(statement);
        return statement;
    }

    public List<SettlementStatement> statements() {
        return statementMapper.selectList(new LambdaQueryWrapper<SettlementStatement>()
                .orderByDesc(SettlementStatement::getId).last("LIMIT 50"));
    }

    public List<SettlementLine> lines(long statementId) {
        return lineMapper.selectList(new LambdaQueryWrapper<SettlementLine>()
                .eq(SettlementLine::getStatementId, statementId)
                .orderByAsc(SettlementLine::getId));
    }

    /** Per-technician income totals for the report chart. */
    public record TechnicianIncome(Long technicianId, BigDecimal income, long orderCount) {
    }

    public List<TechnicianIncome> technicianIncome(long statementId) {
        return lines(statementId).stream()
                .collect(java.util.stream.Collectors.groupingBy(
                        l -> l.getTechnicianId() == null ? -1L : l.getTechnicianId()))
                .entrySet().stream()
                .map(e -> new TechnicianIncome(e.getKey(),
                        e.getValue().stream().map(SettlementLine::getTechnicianIncome)
                                .reduce(BigDecimal.ZERO, BigDecimal::add),
                        e.getValue().size()))
                .sorted(java.util.Comparator.comparing(TechnicianIncome::income).reversed())
                .toList();
    }

    public byte[] exportExcel(long statementId) {
        SettlementStatement statement = statementMapper.selectById(statementId);
        if (statement == null) {
            throw BusinessException.notFound("settlement statement not found: " + statementId);
        }
        List<SettlementLine> lines = lines(statementId);
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("settlement");
            Row header = sheet.createRow(0);
            String[] columns = {"Order No", "Technician ID", "Gross", "Platform Fee", "Technician Income"};
            for (int i = 0; i < columns.length; i++) {
                header.createCell(i).setCellValue(columns[i]);
            }
            int rowNo = 1;
            for (SettlementLine line : lines) {
                Row row = sheet.createRow(rowNo++);
                row.createCell(0).setCellValue(line.getOrderNo());
                row.createCell(1).setCellValue(line.getTechnicianId() == null ? "" : String.valueOf(line.getTechnicianId()));
                row.createCell(2).setCellValue(line.getGrossAmount().doubleValue());
                row.createCell(3).setCellValue(line.getPlatformFee().doubleValue());
                row.createCell(4).setCellValue(line.getTechnicianIncome().doubleValue());
            }
            Row total = sheet.createRow(rowNo);
            total.createCell(0).setCellValue("TOTAL (" + statement.getOrderCount() + " orders)");
            total.createCell(2).setCellValue(statement.getGrossAmount().doubleValue());
            total.createCell(3).setCellValue(statement.getPlatformFee().doubleValue());
            total.createCell(4).setCellValue(statement.getTechnicianIncome().doubleValue());
            for (int i = 0; i < columns.length; i++) {
                sheet.autoSizeColumn(i);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("failed to export settlement excel", e);
        }
    }

    private long requireTenant(Long tenantIdFilter) {
        if (tenantIdFilter == null) {
            throw BusinessException.badRequest("platform admin must specify tenantId");
        }
        return tenantIdFilter;
    }
}

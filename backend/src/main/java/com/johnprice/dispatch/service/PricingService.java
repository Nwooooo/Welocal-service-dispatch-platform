package com.johnprice.dispatch.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.johnprice.dispatch.common.BusinessException;
import com.johnprice.dispatch.domain.Coupon;
import com.johnprice.dispatch.domain.RegionPrice;
import com.johnprice.dispatch.domain.ServiceItem;
import com.johnprice.dispatch.mapper.CouponMapper;
import com.johnprice.dispatch.mapper.RegionPriceMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Price resolution with a frozen snapshot.
 *
 * <p>Region price beats base price; urgent orders add a percentage fee;
 * coupons subtract a fixed amount above a threshold. The resolved numbers and
 * a human-readable rule trace are copied onto the order at creation time, so
 * editing prices tomorrow never rewrites yesterday's orders or settlements.
 */
@Service
public class PricingService {

    public static final BigDecimal URGENT_RATE = new BigDecimal("0.30");

    private final RegionPriceMapper regionPriceMapper;
    private final CouponMapper couponMapper;

    public PricingService(RegionPriceMapper regionPriceMapper, CouponMapper couponMapper) {
        this.regionPriceMapper = regionPriceMapper;
        this.couponMapper = couponMapper;
    }

    public record PriceSnapshot(BigDecimal unitPrice, BigDecimal urgentFee,
                                BigDecimal discountAmount, BigDecimal totalAmount,
                                String pricingDetail) {
    }

    public PriceSnapshot quote(ServiceItem item, String regionCode, boolean urgent, String couponCode) {
        RegionPrice regionPrice = regionPriceMapper.selectOne(new LambdaQueryWrapper<RegionPrice>()
                .eq(RegionPrice::getTenantId, item.getTenantId())
                .eq(RegionPrice::getServiceItemId, item.getId())
                .eq(RegionPrice::getRegionCode, regionCode)
                .last("LIMIT 1"));

        BigDecimal unitPrice = regionPrice != null ? regionPrice.getPrice() : item.getBasePrice();
        StringBuilder detail = new StringBuilder();
        detail.append(regionPrice != null
                ? "region price " + regionCode + " = " + money(unitPrice)
                : "base price = " + money(unitPrice));

        BigDecimal urgentFee = BigDecimal.ZERO;
        if (urgent) {
            urgentFee = unitPrice.multiply(URGENT_RATE).setScale(2, RoundingMode.HALF_UP);
            detail.append("; urgent +30% = ").append(money(urgentFee));
        }

        BigDecimal discount = BigDecimal.ZERO;
        if (couponCode != null && !couponCode.isBlank()) {
            Coupon coupon = couponMapper.selectOne(new LambdaQueryWrapper<Coupon>()
                    .eq(Coupon::getTenantId, item.getTenantId())
                    .eq(Coupon::getCode, couponCode)
                    .eq(Coupon::getStatus, "ACTIVE")
                    .last("LIMIT 1"));
            if (coupon == null) {
                throw BusinessException.badRequest("coupon not found or inactive: " + couponCode);
            }
            BigDecimal subtotal = unitPrice.add(urgentFee);
            if (subtotal.compareTo(coupon.getMinAmount()) < 0) {
                throw BusinessException.badRequest(
                        "coupon " + couponCode + " requires order amount >= " + money(coupon.getMinAmount()));
            }
            discount = coupon.getAmount().min(subtotal);
            detail.append("; coupon ").append(couponCode).append(" -").append(money(discount));
        }

        BigDecimal total = unitPrice.add(urgentFee).subtract(discount)
                .setScale(2, RoundingMode.HALF_UP);
        detail.append("; total = ").append(money(total));
        return new PriceSnapshot(money(unitPrice), money(urgentFee), money(discount), total, detail.toString());
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}

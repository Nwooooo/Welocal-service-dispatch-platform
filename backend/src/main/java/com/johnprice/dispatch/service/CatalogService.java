package com.johnprice.dispatch.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.johnprice.dispatch.common.BusinessException;
import com.johnprice.dispatch.domain.AppUser;
import com.johnprice.dispatch.domain.Consumable;
import com.johnprice.dispatch.domain.RegionPrice;
import com.johnprice.dispatch.domain.Role;
import com.johnprice.dispatch.domain.ServiceCategory;
import com.johnprice.dispatch.domain.ServiceItem;
import com.johnprice.dispatch.domain.Technician;
import com.johnprice.dispatch.domain.TechnicianSkill;
import com.johnprice.dispatch.domain.Tenant;
import com.johnprice.dispatch.mapper.AppUserMapper;
import com.johnprice.dispatch.mapper.ConsumableMapper;
import com.johnprice.dispatch.mapper.RegionPriceMapper;
import com.johnprice.dispatch.mapper.ServiceCategoryMapper;
import com.johnprice.dispatch.mapper.ServiceItemMapper;
import com.johnprice.dispatch.mapper.TechnicianMapper;
import com.johnprice.dispatch.mapper.TechnicianSkillMapper;
import com.johnprice.dispatch.mapper.TenantMapper;
import com.johnprice.dispatch.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Service catalogue, regional pricing, technicians and consumables. */
@Service
public class CatalogService {

    private final TenantMapper tenantMapper;
    private final ServiceCategoryMapper categoryMapper;
    private final ServiceItemMapper serviceItemMapper;
    private final RegionPriceMapper regionPriceMapper;
    private final TechnicianMapper technicianMapper;
    private final TechnicianSkillMapper skillMapper;
    private final AppUserMapper userMapper;
    private final ConsumableMapper consumableMapper;

    public CatalogService(TenantMapper tenantMapper,
                          ServiceCategoryMapper categoryMapper,
                          ServiceItemMapper serviceItemMapper,
                          RegionPriceMapper regionPriceMapper,
                          TechnicianMapper technicianMapper,
                          TechnicianSkillMapper skillMapper,
                          AppUserMapper userMapper,
                          ConsumableMapper consumableMapper) {
        this.tenantMapper = tenantMapper;
        this.categoryMapper = categoryMapper;
        this.serviceItemMapper = serviceItemMapper;
        this.regionPriceMapper = regionPriceMapper;
        this.technicianMapper = technicianMapper;
        this.skillMapper = skillMapper;
        this.userMapper = userMapper;
        this.consumableMapper = consumableMapper;
    }

    public List<Tenant> tenants(CurrentUser operator) {
        if (!operator.isPlatformAdmin()) {
            Tenant own = tenantMapper.selectById(operator.tenantId());
            return own == null ? List.of() : List.of(own);
        }
        return tenantMapper.selectList(new LambdaQueryWrapper<Tenant>().orderByAsc(Tenant::getId));
    }

    public List<ServiceCategory> categories() {
        return categoryMapper.selectList(new LambdaQueryWrapper<ServiceCategory>()
                .orderByAsc(ServiceCategory::getSortNo).orderByAsc(ServiceCategory::getId));
    }

    public List<ServiceItem> serviceItems() {
        return serviceItemMapper.selectList(new LambdaQueryWrapper<ServiceItem>()
                .orderByAsc(ServiceItem::getCategoryId).orderByAsc(ServiceItem::getId));
    }

    public List<RegionPrice> regionPrices() {
        return regionPriceMapper.selectList(new LambdaQueryWrapper<RegionPrice>()
                .orderByAsc(RegionPrice::getServiceItemId));
    }

    @Transactional
    public ServiceItem createServiceItem(CurrentUser operator, Long categoryId, String name,
                                         String skillCode, BigDecimal basePrice, int durationMinutes) {
        requireMerchantAdmin(operator);
        ServiceItem item = new ServiceItem();
        item.setTenantId(operator.tenantId());
        item.setCategoryId(categoryId);
        item.setName(name);
        item.setSkillCode(skillCode);
        item.setBasePrice(basePrice);
        item.setDurationMinutes(durationMinutes);
        item.setStatus("ON_SALE");
        serviceItemMapper.insert(item);
        return item;
    }

    @Transactional
    public RegionPrice upsertRegionPrice(CurrentUser operator, Long serviceItemId,
                                         String regionCode, BigDecimal price) {
        requireMerchantAdmin(operator);
        ServiceItem item = serviceItemMapper.selectById(serviceItemId);
        if (item == null) {
            throw BusinessException.notFound("service item not found: " + serviceItemId);
        }
        RegionPrice existing = regionPriceMapper.selectOne(new LambdaQueryWrapper<RegionPrice>()
                .eq(RegionPrice::getServiceItemId, serviceItemId)
                .eq(RegionPrice::getRegionCode, regionCode)
                .last("LIMIT 1"));
        if (existing != null) {
            existing.setPrice(price);
            regionPriceMapper.updateById(existing);
            return existing;
        }
        RegionPrice created = new RegionPrice();
        created.setTenantId(operator.tenantId());
        created.setServiceItemId(serviceItemId);
        created.setRegionCode(regionCode);
        created.setPrice(price);
        regionPriceMapper.insert(created);
        return created;
    }

    public record TechnicianView(Long id, Long userId, String displayName, String regionCode,
                                 BigDecimal rating, String status, List<String> skills) {
    }

    public List<TechnicianView> technicians() {
        List<Technician> technicians = technicianMapper.selectList(
                new LambdaQueryWrapper<Technician>().orderByAsc(Technician::getId));
        Map<Long, List<String>> skillsByTechnician = skillMapper.selectList(null).stream()
                .collect(Collectors.groupingBy(TechnicianSkill::getTechnicianId,
                        Collectors.mapping(TechnicianSkill::getSkillCode, Collectors.toList())));
        return technicians.stream().map(t -> {
            AppUser user = userMapper.selectById(t.getUserId());
            return new TechnicianView(t.getId(), t.getUserId(),
                    user == null ? "#" + t.getUserId() : user.getDisplayName(),
                    t.getRegionCode(), t.getRating(), t.getStatus(),
                    skillsByTechnician.getOrDefault(t.getId(), List.of()));
        }).toList();
    }

    public List<AppUser> customers() {
        return userMapper.selectList(new LambdaQueryWrapper<AppUser>()
                .eq(AppUser::getRole, Role.CUSTOMER.name())
                .orderByAsc(AppUser::getId))
                .stream().map(u -> {
                    u.setPasswordHash(null);
                    return u;
                }).toList();
    }

    public List<Consumable> consumables() {
        return consumableMapper.selectList(new LambdaQueryWrapper<Consumable>()
                .orderByAsc(Consumable::getId));
    }

    private void requireMerchantAdmin(CurrentUser operator) {
        if (operator.role() != Role.MERCHANT_ADMIN && operator.role() != Role.PLATFORM_ADMIN) {
            throw BusinessException.forbidden("only merchant admin can edit catalogue/pricing");
        }
        if (operator.isPlatformAdmin()) {
            throw BusinessException.badRequest(
                    "platform admin edits catalogue via the merchant account (tenant scope)");
        }
    }
}

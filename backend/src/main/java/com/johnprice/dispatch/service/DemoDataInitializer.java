package com.johnprice.dispatch.service;

import com.johnprice.dispatch.domain.AppUser;
import com.johnprice.dispatch.domain.Consumable;
import com.johnprice.dispatch.domain.Coupon;
import com.johnprice.dispatch.domain.RegionPrice;
import com.johnprice.dispatch.domain.Role;
import com.johnprice.dispatch.domain.ServiceCategory;
import com.johnprice.dispatch.domain.ServiceConsumable;
import com.johnprice.dispatch.domain.ServiceItem;
import com.johnprice.dispatch.domain.ServiceOrder;
import com.johnprice.dispatch.domain.Technician;
import com.johnprice.dispatch.domain.TechnicianSkill;
import com.johnprice.dispatch.domain.Tenant;
import com.johnprice.dispatch.mapper.AppUserMapper;
import com.johnprice.dispatch.mapper.ConsumableMapper;
import com.johnprice.dispatch.mapper.CouponMapper;
import com.johnprice.dispatch.mapper.IdempotencyRecordMapper;
import com.johnprice.dispatch.mapper.NotificationMapper;
import com.johnprice.dispatch.mapper.OrderConsumableMapper;
import com.johnprice.dispatch.mapper.OrderStatusLogMapper;
import com.johnprice.dispatch.mapper.RegionPriceMapper;
import com.johnprice.dispatch.mapper.ServiceCategoryMapper;
import com.johnprice.dispatch.mapper.ServiceConsumableMapper;
import com.johnprice.dispatch.mapper.ServiceItemMapper;
import com.johnprice.dispatch.mapper.ServiceOrderMapper;
import com.johnprice.dispatch.mapper.SettlementLineMapper;
import com.johnprice.dispatch.mapper.SettlementStatementMapper;
import com.johnprice.dispatch.mapper.TechnicianMapper;
import com.johnprice.dispatch.mapper.TechnicianSkillMapper;
import com.johnprice.dispatch.mapper.TenantMapper;
import com.johnprice.dispatch.security.CurrentUser;
import com.johnprice.dispatch.security.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Fictional demo data only — no real customers, addresses or phone numbers.
 * Seeded through the real service layer where practical, so audit logs,
 * price snapshots and notifications look exactly like live traffic.
 * All demo accounts use password {@code demo1234} (see README).
 */
/**
 * Demo seeding is ON only when app.demo.enabled=true (the default demo
 * profile). Production deployments must set APP_DEMO_ENABLED=false so no
 * public weak-password accounts are ever created on an empty database.
 */
@Component
@ConditionalOnProperty(name = "app.demo.enabled", havingValue = "true", matchIfMissing = true)
public class DemoDataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);
    public static final String DEMO_PASSWORD = "demo1234";

    private final TenantMapper tenantMapper;
    private final AppUserMapper userMapper;
    private final ServiceCategoryMapper categoryMapper;
    private final ServiceItemMapper serviceItemMapper;
    private final RegionPriceMapper regionPriceMapper;
    private final CouponMapper couponMapper;
    private final TechnicianMapper technicianMapper;
    private final TechnicianSkillMapper skillMapper;
    private final ConsumableMapper consumableMapper;
    private final ServiceConsumableMapper serviceConsumableMapper;
    private final ServiceOrderMapper orderMapper;
    private final OrderStatusLogMapper logMapper;
    private final OrderConsumableMapper orderConsumableMapper;
    private final NotificationMapper notificationMapper;
    private final IdempotencyRecordMapper idempotencyMapper;
    private final SettlementStatementMapper statementMapper;
    private final SettlementLineMapper lineMapper;
    private final OrderService orderService;
    private final PasswordEncoder passwordEncoder;

    private final Map<String, AppUser> users = new HashMap<>();
    private final Map<String, ServiceItem> items = new HashMap<>();
    private final Map<String, Technician> technicians = new HashMap<>();

    public DemoDataInitializer(TenantMapper tenantMapper, AppUserMapper userMapper,
                               ServiceCategoryMapper categoryMapper, ServiceItemMapper serviceItemMapper,
                               RegionPriceMapper regionPriceMapper, CouponMapper couponMapper,
                               TechnicianMapper technicianMapper, TechnicianSkillMapper skillMapper,
                               ConsumableMapper consumableMapper,
                               ServiceConsumableMapper serviceConsumableMapper,
                               ServiceOrderMapper orderMapper, OrderStatusLogMapper logMapper,
                               OrderConsumableMapper orderConsumableMapper,
                               NotificationMapper notificationMapper,
                               IdempotencyRecordMapper idempotencyMapper,
                               SettlementStatementMapper statementMapper,
                               SettlementLineMapper lineMapper,
                               OrderService orderService, PasswordEncoder passwordEncoder) {
        this.tenantMapper = tenantMapper;
        this.userMapper = userMapper;
        this.categoryMapper = categoryMapper;
        this.serviceItemMapper = serviceItemMapper;
        this.regionPriceMapper = regionPriceMapper;
        this.couponMapper = couponMapper;
        this.technicianMapper = technicianMapper;
        this.skillMapper = skillMapper;
        this.consumableMapper = consumableMapper;
        this.serviceConsumableMapper = serviceConsumableMapper;
        this.orderMapper = orderMapper;
        this.logMapper = logMapper;
        this.orderConsumableMapper = orderConsumableMapper;
        this.notificationMapper = notificationMapper;
        this.idempotencyMapper = idempotencyMapper;
        this.statementMapper = statementMapper;
        this.lineMapper = lineMapper;
        this.orderService = orderService;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        TenantContext.set(TenantContext.PLATFORM_TENANT_ID);
        try {
            if (tenantMapper.selectCount(null) == 0) {
                seed();
                log.info("demo data seeded (accounts and password are documented in README; disable app.demo.enabled in production)");
            }
        } finally {
            TenantContext.clear();
        }
    }

    /** Wipe and reseed. Platform-admin only; enforced by the controller. */
    public synchronized void reset() {
        TenantContext.set(TenantContext.PLATFORM_TENANT_ID);
        try {
            lineMapper.delete(null);
            statementMapper.delete(null);
            notificationMapper.delete(null);
            idempotencyMapper.delete(null);
            orderConsumableMapper.delete(null);
            logMapper.delete(null);
            orderMapper.delete(null);
            serviceConsumableMapper.delete(null);
            consumableMapper.delete(null);
            skillMapper.delete(null);
            technicianMapper.delete(null);
            couponMapper.delete(null);
            regionPriceMapper.delete(null);
            serviceItemMapper.delete(null);
            categoryMapper.delete(null);
            userMapper.delete(null);
            tenantMapper.delete(null);
            users.clear();
            items.clear();
            technicians.clear();
            seed();
        } finally {
            TenantContext.clear();
        }
    }

    private void seed() {
        Tenant anxin = tenant("anxin", "安心到家 (Anxin Home Services)");
        Tenant kuaixiu = tenant("kuaixiu", "快修到家 (Kuaixiu Repairs)");

        user(0L, "platform", "Platform Admin", Role.PLATFORM_ADMIN);
        user(anxin.getId(), "merchant1", "Merchant Admin · Anxin", Role.MERCHANT_ADMIN);
        user(anxin.getId(), "dispatcher1", "Dispatcher · Anxin", Role.DISPATCHER);
        user(anxin.getId(), "tech1", "Technician Wang", Role.TECHNICIAN);
        user(anxin.getId(), "tech2", "Technician Li", Role.TECHNICIAN);
        user(anxin.getId(), "tech3", "Technician Zhao", Role.TECHNICIAN);
        user(anxin.getId(), "customer1", "Customer Chen", Role.CUSTOMER);
        user(anxin.getId(), "customer2", "Customer Liu", Role.CUSTOMER);
        user(kuaixiu.getId(), "merchant2", "Merchant Admin · Kuaixiu", Role.MERCHANT_ADMIN);
        user(kuaixiu.getId(), "dispatcher2", "Dispatcher · Kuaixiu", Role.DISPATCHER);
        user(kuaixiu.getId(), "tech4", "Technician Sun", Role.TECHNICIAN);
        user(kuaixiu.getId(), "customer3", "Customer Zhou", Role.CUSTOMER);

        ServiceCategory cleaning = category(anxin.getId(), "保洁 Cleaning", 1);
        ServiceCategory repair = category(anxin.getId(), "维修 Repair", 2);
        ServiceItem dailyClean = item(anxin.getId(), cleaning.getId(), "日常保洁 Daily Cleaning",
                "CLEANING", "120.00", 120);
        ServiceItem deepClean = item(anxin.getId(), cleaning.getId(), "深度保洁 Deep Cleaning",
                "CLEANING", "260.00", 240);
        ServiceItem acClean = item(anxin.getId(), repair.getId(), "空调清洗 AC Cleaning",
                "APPLIANCE", "180.00", 90);
        ServiceItem plumbing = item(anxin.getId(), repair.getId(), "水管维修 Plumbing Repair",
                "PLUMBING", "150.00", 60);
        items.put("dailyClean", dailyClean);
        items.put("deepClean", deepClean);
        items.put("acClean", acClean);
        items.put("plumbing", plumbing);

        regionPrice(anxin.getId(), dailyClean.getId(), "BEILIN", "130.00");
        regionPrice(anxin.getId(), dailyClean.getId(), "YANTA", "110.00");
        regionPrice(anxin.getId(), acClean.getId(), "BEILIN", "199.00");
        coupon(anxin.getId(), "WELCOME20", "20.00", "100.00");

        ServiceCategory kuaixiuRepair = category(kuaixiu.getId(), "维修 Repair", 1);
        ServiceItem applianceFix = item(kuaixiu.getId(), kuaixiuRepair.getId(),
                "家电维修 Appliance Repair", "APPLIANCE", "160.00", 90);
        item(kuaixiu.getId(), kuaixiuRepair.getId(), "开锁 Locksmith", "LOCKSMITH", "100.00", 45);
        items.put("applianceFix", applianceFix);
        coupon(kuaixiu.getId(), "NEW15", "15.00", "80.00");

        technician(anxin.getId(), "tech1", "BEILIN", "4.90", "CLEANING", "APPLIANCE");
        technician(anxin.getId(), "tech2", "BEILIN", "4.80", "PLUMBING", "APPLIANCE");
        technician(anxin.getId(), "tech3", "YANTA", "4.70", "CLEANING");
        technician(kuaixiu.getId(), "tech4", "BEILIN", "4.85", "APPLIANCE", "LOCKSMITH");

        Consumable detergent = consumable(anxin.getId(), "清洁剂 Detergent", "bottle", 50);
        Consumable cloth = consumable(anxin.getId(), "抹布 Cleaning Cloth", "pcs", 200);
        Consumable acCover = consumable(anxin.getId(), "空调清洗罩 AC Wash Cover", "pcs", 30);
        Consumable tape = consumable(anxin.getId(), "生料带 PTFE Tape", "roll", 80);
        recipe(anxin.getId(), dailyClean.getId(), detergent.getId(), 1);
        recipe(anxin.getId(), dailyClean.getId(), cloth.getId(), 2);
        recipe(anxin.getId(), deepClean.getId(), detergent.getId(), 2);
        recipe(anxin.getId(), deepClean.getId(), cloth.getId(), 4);
        recipe(anxin.getId(), acClean.getId(), acCover.getId(), 1);
        recipe(anxin.getId(), plumbing.getId(), tape.getId(), 1);

        seedOrders(anxin, kuaixiu);
    }

    private void seedOrders(Tenant anxin, Tenant kuaixiu) {
        LocalDateTime now = LocalDateTime.now().withMinute(0).withSecond(0).withNano(0);

        // Two confirmed orders so settlement has something to settle.
        ServiceOrder confirmed1 = createOrder("customer1", items.get("dailyClean"),
                "BEILIN", now.minusDays(1).withHour(9), false, null);
        walkToConfirmed(confirmed1, "dispatcher1", 5, "准时、干净。");

        ServiceOrder confirmed2 = createOrder("customer2", items.get("acClean"),
                "BEILIN", now.minusDays(2).withHour(14), true, "WELCOME20");
        walkToConfirmed(confirmed2, "dispatcher1", 5, "空调洗得很彻底。");

        // Waiting for dispatch.
        createOrder("customer2", items.get("deepClean"),
                "YANTA", now.plusDays(1).withHour(10), false, null);

        // Assigned, waiting for acceptance.
        ServiceOrder assigned = createOrder("customer1", items.get("plumbing"),
                "BEILIN", now.plusDays(1).withHour(15), false, null);
        asUser("dispatcher1", () -> orderService.assign(
                assigned.getId(), technicians.get("tech2").getId(), current("dispatcher1")));

        // In service right now (consumables already deducted).
        ServiceOrder inService = createOrder("customer1", items.get("dailyClean"),
                "BEILIN", now.minusHours(1), false, null);
        asUser("dispatcher1", () -> orderService.autoDispatch(inService.getId(), current("dispatcher1")));
        ServiceOrder dispatched = orderMapper.selectById(inService.getId());
        String techUsername = usernameOfTechnician(dispatched.getTechnicianId());
        for (String action : new String[]{"ACCEPT", "DEPART", "ARRIVE", "START"}) {
            asUser(techUsername, () -> orderService.technicianAction(
                    inService.getId(), action, "demo seed", current(techUsername)));
        }

        // Second tenant, untouched by the first: isolation you can click through.
        createOrder("customer3", items.get("applianceFix"),
                "BEILIN", now.plusDays(1).withHour(11), false, "NEW15");
    }

    private ServiceOrder createOrder(String customerUsername, ServiceItem item, String region,
                                     LocalDateTime start, boolean urgent, String couponCode) {
        AppUser customer = users.get(customerUsername);
        return asUser(customerUsername, () -> orderService.create(
                new OrderService.CreateOrderCommand(null, null, item.getId(), region,
                        "Demo address, " + region + " district (fictional)",
                        start, urgent, couponCode, "demo seed order"),
                current(customerUsername), null));
    }

    private void walkToConfirmed(ServiceOrder order, String dispatcherUsername,
                                 int rating, String comment) {
        asUser(dispatcherUsername, () -> orderService.autoDispatch(order.getId(), current(dispatcherUsername)));
        ServiceOrder dispatched = orderMapper.selectById(order.getId());
        String techUsername = usernameOfTechnician(dispatched.getTechnicianId());
        for (String action : new String[]{"ACCEPT", "DEPART", "ARRIVE", "START", "COMPLETE"}) {
            asUser(techUsername, () -> orderService.technicianAction(
                    order.getId(), action, "demo seed", current(techUsername)));
        }
        AppUser customer = userMapper.selectById(order.getCustomerId());
        asUser(customer.getUsername(), () -> orderService.confirm(
                order.getId(), rating, comment, current(customer.getUsername())));
    }

    // ---- small builders ----------------------------------------------------

    private Tenant tenant(String code, String name) {
        Tenant tenant = new Tenant();
        tenant.setCode(code);
        tenant.setName(name);
        tenant.setStatus("ACTIVE");
        tenantMapper.insert(tenant);
        return tenant;
    }

    private void user(Long tenantId, String username, String displayName, Role role) {
        AppUser user = new AppUser();
        user.setTenantId(tenantId);
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(DEMO_PASSWORD));
        user.setDisplayName(displayName);
        user.setRole(role.name());
        user.setPhone("1380000" + String.format("%04d", users.size() + 1));
        user.setStatus("ACTIVE");
        userMapper.insert(user);
        users.put(username, user);
    }

    private ServiceCategory category(Long tenantId, String name, int sortNo) {
        ServiceCategory category = new ServiceCategory();
        category.setTenantId(tenantId);
        category.setName(name);
        category.setSortNo(sortNo);
        categoryMapper.insert(category);
        return category;
    }

    private ServiceItem item(Long tenantId, Long categoryId, String name, String skillCode,
                             String basePrice, int durationMinutes) {
        ServiceItem item = new ServiceItem();
        item.setTenantId(tenantId);
        item.setCategoryId(categoryId);
        item.setName(name);
        item.setSkillCode(skillCode);
        item.setBasePrice(new BigDecimal(basePrice));
        item.setDurationMinutes(durationMinutes);
        item.setStatus("ON_SALE");
        serviceItemMapper.insert(item);
        return item;
    }

    private void regionPrice(Long tenantId, Long itemId, String region, String price) {
        RegionPrice regionPrice = new RegionPrice();
        regionPrice.setTenantId(tenantId);
        regionPrice.setServiceItemId(itemId);
        regionPrice.setRegionCode(region);
        regionPrice.setPrice(new BigDecimal(price));
        regionPriceMapper.insert(regionPrice);
    }

    private void coupon(Long tenantId, String code, String amount, String minAmount) {
        Coupon coupon = new Coupon();
        coupon.setTenantId(tenantId);
        coupon.setCode(code);
        coupon.setAmount(new BigDecimal(amount));
        coupon.setMinAmount(new BigDecimal(minAmount));
        coupon.setStatus("ACTIVE");
        couponMapper.insert(coupon);
    }

    private void technician(Long tenantId, String username, String region, String rating,
                            String... skills) {
        Technician technician = new Technician();
        technician.setTenantId(tenantId);
        technician.setUserId(users.get(username).getId());
        technician.setRegionCode(region);
        technician.setRating(new BigDecimal(rating));
        technician.setStatus("AVAILABLE");
        technicianMapper.insert(technician);
        technicians.put(username, technician);
        for (String skill : skills) {
            TechnicianSkill technicianSkill = new TechnicianSkill();
            technicianSkill.setTenantId(tenantId);
            technicianSkill.setTechnicianId(technician.getId());
            technicianSkill.setSkillCode(skill);
            skillMapper.insert(technicianSkill);
        }
    }

    private Consumable consumable(Long tenantId, String name, String unit, int stock) {
        Consumable consumable = new Consumable();
        consumable.setTenantId(tenantId);
        consumable.setName(name);
        consumable.setUnit(unit);
        consumable.setStockQty(stock);
        consumable.setVersion(0);
        consumableMapper.insert(consumable);
        return consumable;
    }

    private void recipe(Long tenantId, Long itemId, Long consumableId, int qty) {
        ServiceConsumable recipe = new ServiceConsumable();
        recipe.setTenantId(tenantId);
        recipe.setServiceItemId(itemId);
        recipe.setConsumableId(consumableId);
        recipe.setQty(qty);
        serviceConsumableMapper.insert(recipe);
    }

    private CurrentUser current(String username) {
        AppUser user = users.get(username);
        if (user == null) {
            user = userMapper.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<AppUser>()
                    .eq(AppUser::getUsername, username).last("LIMIT 1"));
            users.put(username, user);
        }
        return new CurrentUser(user.getId(), user.getTenantId(), username, Role.valueOf(user.getRole()));
    }

    private String usernameOfTechnician(Long technicianId) {
        Technician technician = technicianMapper.selectById(technicianId);
        AppUser user = userMapper.selectById(technician.getUserId());
        return user.getUsername();
    }

    private <T> T asUser(String username, java.util.function.Supplier<T> action) {
        CurrentUser user = current(username);
        Long previous = TenantContext.get();
        TenantContext.set(user.tenantId());
        try {
            return action.get();
        } finally {
            TenantContext.set(previous);
        }
    }

    private void asUser(String username, Runnable action) {
        asUser(username, () -> {
            action.run();
            return null;
        });
    }
}

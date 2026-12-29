package com.johnprice.dispatch.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.johnprice.dispatch.common.BusinessException;
import com.johnprice.dispatch.domain.OrderStatus;
import com.johnprice.dispatch.domain.ServiceItem;
import com.johnprice.dispatch.domain.ServiceOrder;
import com.johnprice.dispatch.domain.Technician;
import com.johnprice.dispatch.domain.TechnicianSkill;
import com.johnprice.dispatch.mapper.ServiceItemMapper;
import com.johnprice.dispatch.mapper.ServiceOrderMapper;
import com.johnprice.dispatch.mapper.TechnicianMapper;
import com.johnprice.dispatch.mapper.TechnicianSkillMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Rule-based dispatch: region + skill are hard filters, schedule overlap is a
 * hard exclusion, then least-loaded wins (rating breaks ties).
 *
 * <p>The overlap check is the concurrency-critical part. Two dispatchers
 * assigning the same technician to overlapping orders is prevented by
 * re-checking overlap inside the assignment transaction together with the
 * order's optimistic-lock version; a production deployment would add a
 * database exclusion constraint or a per-technician lock row on top.
 */
@Service
public class DispatchService {

    /** Statuses that occupy a technician's schedule. */
    static final List<String> OCCUPYING_STATUSES = List.of(
            OrderStatus.ASSIGNED.name(), OrderStatus.ACCEPTED.name(),
            OrderStatus.EN_ROUTE.name(), OrderStatus.ARRIVED.name(),
            OrderStatus.IN_SERVICE.name());

    private final TechnicianMapper technicianMapper;
    private final TechnicianSkillMapper skillMapper;
    private final ServiceOrderMapper orderMapper;
    private final ServiceItemMapper serviceItemMapper;

    public DispatchService(TechnicianMapper technicianMapper,
                           TechnicianSkillMapper skillMapper,
                           ServiceOrderMapper orderMapper,
                           ServiceItemMapper serviceItemMapper) {
        this.technicianMapper = technicianMapper;
        this.skillMapper = skillMapper;
        this.orderMapper = orderMapper;
        this.serviceItemMapper = serviceItemMapper;
    }

    public record Candidate(Technician technician, long activeLoad) {
    }

    public List<Candidate> candidatesFor(ServiceOrder order) {
        ServiceItem item = serviceItemMapper.selectById(order.getServiceItemId());
        if (item == null) {
            throw BusinessException.notFound("service item not found: " + order.getServiceItemId());
        }
        Set<Long> skilledIds = skillMapper.selectList(new LambdaQueryWrapper<TechnicianSkill>()
                        .eq(TechnicianSkill::getSkillCode, item.getSkillCode()))
                .stream().map(TechnicianSkill::getTechnicianId).collect(Collectors.toSet());
        if (skilledIds.isEmpty()) {
            return List.of();
        }
        List<Technician> technicians = technicianMapper.selectList(new LambdaQueryWrapper<Technician>()
                .in(Technician::getId, skilledIds)
                .eq(Technician::getRegionCode, order.getRegionCode())
                .eq(Technician::getStatus, "AVAILABLE"));
        return technicians.stream()
                .filter(t -> !hasScheduleConflict(t.getId(), order))
                .map(t -> new Candidate(t, activeLoad(t.getId(), order.getScheduledStart())))
                .sorted(Comparator.comparingLong(Candidate::activeLoad)
                        .thenComparing(c -> c.technician().getRating(), Comparator.reverseOrder()))
                .toList();
    }

    /** Best technician for the order, or a 409 explaining why nobody fits. */
    public Technician pickBest(ServiceOrder order) {
        List<Candidate> candidates = candidatesFor(order);
        if (candidates.isEmpty()) {
            throw BusinessException.conflict(
                    "no available technician for region " + order.getRegionCode()
                            + " at " + order.getScheduledStart()
                            + " (region/skill/schedule filters excluded everyone)");
        }
        return candidates.get(0).technician();
    }

    /** Guard used by both auto-dispatch and manual re-assignment. */
    public void assertNoConflict(long technicianId, ServiceOrder order) {
        if (hasScheduleConflict(technicianId, order)) {
            throw BusinessException.conflict(
                    "technician " + technicianId + " already has an overlapping order in "
                            + order.getScheduledStart() + " .. " + order.getScheduledEnd());
        }
    }

    public boolean hasScheduleConflict(long technicianId, ServiceOrder order) {
        Long count = orderMapper.selectCount(new LambdaQueryWrapper<ServiceOrder>()
                .eq(ServiceOrder::getTechnicianId, technicianId)
                .in(ServiceOrder::getStatus, OCCUPYING_STATUSES)
                .ne(ServiceOrder::getId, order.getId() == null ? -1L : order.getId())
                .lt(ServiceOrder::getScheduledStart, order.getScheduledEnd())
                .gt(ServiceOrder::getScheduledEnd, order.getScheduledStart()));
        return count != null && count > 0;
    }

    private long activeLoad(long technicianId, LocalDateTime around) {
        Long count = orderMapper.selectCount(new LambdaQueryWrapper<ServiceOrder>()
                .eq(ServiceOrder::getTechnicianId, technicianId)
                .in(ServiceOrder::getStatus, OCCUPYING_STATUSES)
                .ge(ServiceOrder::getScheduledStart, around.toLocalDate().atStartOfDay())
                .lt(ServiceOrder::getScheduledStart, around.toLocalDate().plusDays(1).atStartOfDay()));
        return count == null ? 0 : count;
    }
}

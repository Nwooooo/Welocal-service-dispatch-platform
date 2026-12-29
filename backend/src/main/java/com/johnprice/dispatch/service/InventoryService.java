package com.johnprice.dispatch.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.johnprice.dispatch.common.BusinessException;
import com.johnprice.dispatch.domain.Consumable;
import com.johnprice.dispatch.domain.OrderConsumable;
import com.johnprice.dispatch.domain.ServiceConsumable;
import com.johnprice.dispatch.domain.ServiceOrder;
import com.johnprice.dispatch.mapper.ConsumableMapper;
import com.johnprice.dispatch.mapper.OrderConsumableMapper;
import com.johnprice.dispatch.mapper.ServiceConsumableMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Consumable stock with exactly-once deduction.
 *
 * <p>Each order gets PLANNED rows copied from the service recipe at creation.
 * Deduction flips PLANNED -&gt; DEDUCTED with a conditional update, so a retry,
 * a double click, or a duplicated message can never deduct twice: the second
 * attempt matches zero rows. Cancellation/exception flips DEDUCTED -&gt; RESTORED
 * the same way and returns the stock.
 */
@Service
public class InventoryService {

    private final ServiceConsumableMapper serviceConsumableMapper;
    private final OrderConsumableMapper orderConsumableMapper;
    private final ConsumableMapper consumableMapper;

    public InventoryService(ServiceConsumableMapper serviceConsumableMapper,
                            OrderConsumableMapper orderConsumableMapper,
                            ConsumableMapper consumableMapper) {
        this.serviceConsumableMapper = serviceConsumableMapper;
        this.orderConsumableMapper = orderConsumableMapper;
        this.consumableMapper = consumableMapper;
    }

    /** Copy the service recipe onto the order as PLANNED rows. */
    @Transactional
    public void planForOrder(ServiceOrder order) {
        List<ServiceConsumable> recipe = serviceConsumableMapper.selectList(
                new LambdaQueryWrapper<ServiceConsumable>()
                        .eq(ServiceConsumable::getServiceItemId, order.getServiceItemId()));
        for (ServiceConsumable line : recipe) {
            OrderConsumable planned = new OrderConsumable();
            planned.setTenantId(order.getTenantId());
            planned.setOrderId(order.getId());
            planned.setConsumableId(line.getConsumableId());
            planned.setQty(line.getQty());
            planned.setStatus("PLANNED");
            orderConsumableMapper.insert(planned);
        }
    }

    /** Deduct planned consumables once. Safe to call repeatedly. */
    @Transactional
    public void deductForOrder(ServiceOrder order) {
        for (OrderConsumable line : linesOf(order.getId())) {
            int flipped = orderConsumableMapper.update(null, new LambdaUpdateWrapper<OrderConsumable>()
                    .eq(OrderConsumable::getId, line.getId())
                    .eq(OrderConsumable::getStatus, "PLANNED")
                    .set(OrderConsumable::getStatus, "DEDUCTED"));
            if (flipped == 0) {
                continue; // already deducted or restored: exactly-once guard
            }
            int updated = consumableMapper.update(null, new LambdaUpdateWrapper<Consumable>()
                    .eq(Consumable::getId, line.getConsumableId())
                    .ge(Consumable::getStockQty, line.getQty())
                    .setSql("stock_qty = stock_qty - " + line.getQty()));
            if (updated == 0) {
                throw BusinessException.conflict("insufficient consumable stock, consumableId="
                        + line.getConsumableId());
            }
        }
    }

    /** Return deducted consumables to stock once (cancel / exception path). */
    @Transactional
    public void restoreForOrder(ServiceOrder order) {
        for (OrderConsumable line : linesOf(order.getId())) {
            int flipped = orderConsumableMapper.update(null, new LambdaUpdateWrapper<OrderConsumable>()
                    .eq(OrderConsumable::getId, line.getId())
                    .eq(OrderConsumable::getStatus, "DEDUCTED")
                    .set(OrderConsumable::getStatus, "RESTORED"));
            if (flipped == 0) {
                continue;
            }
            consumableMapper.update(null, new LambdaUpdateWrapper<Consumable>()
                    .eq(Consumable::getId, line.getConsumableId())
                    .setSql("stock_qty = stock_qty + " + line.getQty()));
        }
    }

    public List<OrderConsumable> linesOf(long orderId) {
        return orderConsumableMapper.selectList(new LambdaQueryWrapper<OrderConsumable>()
                .eq(OrderConsumable::getOrderId, orderId)
                .orderByAsc(OrderConsumable::getId));
    }
}

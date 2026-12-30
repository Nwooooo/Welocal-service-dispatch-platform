<script setup lang="ts">
import type { OrderStatusLog, ServiceOrder } from '../api/types'
import { formatTime, money, regionLabel, statusLabel } from '../utils/format'

defineProps<{ order: ServiceOrder; timeline: OrderStatusLog[] }>()
</script>

<template>
  <view class="card">
    <view class="row-between">
      <text class="service">{{ order.serviceName }}</text>
      <text class="status">{{ statusLabel(order.status) }}</text>
    </view>
    <view class="rows">
      <view class="row"><text class="k">订单号</text><text>{{ order.orderNo }}</text></view>
      <view class="row">
        <text class="k">预约</text>
        <text>
          {{ formatTime(order.scheduledStart) }} ~ {{ formatTime(order.scheduledEnd) }}
          <text v-if="order.urgent" class="urgent">加急</text>
        </text>
      </view>
      <view class="row"><text class="k">区域</text><text>{{ regionLabel(order.regionCode) }}</text></view>
      <view class="row"><text class="k">地址</text><text>{{ order.address }}</text></view>
      <view v-if="order.remark" class="row"><text class="k">备注</text><text>{{ order.remark }}</text></view>
      <view class="row">
        <text class="k">师傅</text>
        <text>{{ order.technicianId ? `#${order.technicianId}` : '未派单' }}</text>
      </view>
    </view>
  </view>

  <view class="card">
    <text class="card-title">价格快照</text>
    <view class="rows">
      <view class="row"><text class="k">单价</text><text>{{ money(order.unitPrice) }}</text></view>
      <view class="row"><text class="k">加急费</text><text>{{ money(order.urgentFee) }}</text></view>
      <view class="row">
        <text class="k">优惠{{ order.couponCode ? `（${order.couponCode}）` : '' }}</text>
        <text>-{{ money(order.discountAmount) }}</text>
      </view>
      <view class="row total">
        <text class="k">总价</text><text class="amount">{{ money(order.totalAmount) }}</text>
      </view>
    </view>
    <text class="muted pricing-detail">{{ order.pricingDetail }}</text>
    <view v-if="order.rating" class="rating">
      客户评分：{{ order.rating }} 分{{ order.ratingComment ? ` · ${order.ratingComment}` : '' }}
    </view>
  </view>

  <view class="card">
    <text class="card-title">状态流水</text>
    <view v-if="timeline.length === 0" class="muted">暂无记录</view>
    <view v-for="log in timeline" :key="log.id" class="log">
      <view class="row-between">
        <text>
          {{ log.fromStatus ? statusLabel(log.fromStatus) : '—' }} →
          <text class="log-to">{{ statusLabel(log.toStatus) }}</text>
        </text>
        <text class="muted">{{ formatTime(log.createdAt) }}</text>
      </view>
      <text v-if="log.reason" class="muted log-reason">{{ log.reason }}</text>
    </view>
  </view>
</template>

<style scoped>
.service {
  font-size: 34rpx;
  font-weight: 700;
}
.status {
  font-size: 24rpx;
  padding: 6rpx 20rpx;
  border-radius: 999rpx;
  background: #e8f0f5;
  color: #2c5f7c;
  white-space: nowrap;
}
.card-title {
  display: block;
  font-weight: 600;
  margin-bottom: 8rpx;
}
.rows {
  margin-top: 12rpx;
}
.row {
  display: flex;
  justify-content: space-between;
  gap: 24rpx;
  padding: 12rpx 0;
  border-bottom: 1rpx solid #eef2f5;
  font-size: 27rpx;
}
.row:last-child {
  border-bottom: none;
}
.k {
  color: #8492a6;
  flex-shrink: 0;
}
.urgent {
  color: #c0392b;
  margin-left: 12rpx;
}
.amount {
  font-weight: 700;
  font-size: 32rpx;
}
.pricing-detail {
  display: block;
  margin-top: 12rpx;
  line-height: 1.6;
  word-break: break-all;
}
.rating {
  margin-top: 16rpx;
  color: #b26a00;
}
.log {
  padding: 14rpx 0;
  border-bottom: 1rpx solid #eef2f5;
  font-size: 27rpx;
}
.log:last-child {
  border-bottom: none;
}
.log-to {
  font-weight: 600;
}
.log-reason {
  display: block;
  margin-top: 6rpx;
}
</style>

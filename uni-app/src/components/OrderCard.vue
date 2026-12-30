<script setup lang="ts">
import type { ServiceOrder } from '../api/types'
import { formatTime, money, regionLabel, statusLabel } from '../utils/format'

defineProps<{ order: ServiceOrder }>()
defineEmits<{ (e: 'tap', order: ServiceOrder): void }>()
</script>

<template>
  <view class="card order-card" @click="$emit('tap', order)">
    <view class="row-between">
      <text class="service">{{ order.serviceName }}</text>
      <text class="status" :class="`status-${order.status}`">{{ statusLabel(order.status) }}</text>
    </view>
    <view class="meta">
      <text>{{ formatTime(order.scheduledStart) }} · {{ regionLabel(order.regionCode) }}</text>
      <text v-if="order.urgent" class="urgent">加急</text>
    </view>
    <text class="address">{{ order.address }}</text>
    <view class="row-between footer">
      <text class="muted">{{ order.orderNo }}</text>
      <text class="amount">{{ money(order.totalAmount) }}</text>
    </view>
  </view>
</template>

<style scoped>
.order-card {
  margin-bottom: 20rpx;
}
.service {
  font-size: 32rpx;
  font-weight: 600;
}
.status {
  font-size: 24rpx;
  padding: 6rpx 20rpx;
  border-radius: 999rpx;
  background: #e8f0f5;
  color: #2c5f7c;
  white-space: nowrap;
}
.status-EXCEPTION,
.status-CANCELLED {
  background: #fbeae8;
  color: #c0392b;
}
.status-CONFIRMED {
  background: #e6f4ea;
  color: #1e7d46;
}
.status-COMPLETED {
  background: #fff3e0;
  color: #b26a00;
}
.meta {
  display: flex;
  gap: 16rpx;
  align-items: center;
  margin-top: 14rpx;
  color: #475669;
  font-size: 26rpx;
}
.urgent {
  color: #c0392b;
  border: 1rpx solid #c0392b;
  border-radius: 8rpx;
  padding: 0 10rpx;
  font-size: 22rpx;
}
.address {
  display: block;
  margin-top: 10rpx;
  color: #475669;
  font-size: 26rpx;
}
.footer {
  margin-top: 18rpx;
}
.amount {
  font-weight: 600;
  font-size: 30rpx;
}
</style>

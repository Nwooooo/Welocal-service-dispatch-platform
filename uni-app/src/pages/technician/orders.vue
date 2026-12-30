<script setup lang="ts">
import { ref } from 'vue'
import { onPullDownRefresh, onShow } from '@dcloudio/uni-app'
import { orderApi } from '../../api'
import type { OrderStatus, ServiceOrder } from '../../api/types'
import AppNav from '../../components/AppNav.vue'
import OrderCard from '../../components/OrderCard.vue'
import { guardRole } from '../../store/auth'
import { STATUS_LABELS, toastError } from '../../utils/format'

// Statuses a technician works through; the backend scopes the list to
// orders assigned to the logged-in technician.
const filters: { value: OrderStatus | ''; label: string }[] = [
  { value: '', label: '全部' },
  { value: 'ASSIGNED', label: '待接单' },
  { value: 'ACCEPTED', label: STATUS_LABELS.ACCEPTED },
  { value: 'EN_ROUTE', label: STATUS_LABELS.EN_ROUTE },
  { value: 'ARRIVED', label: STATUS_LABELS.ARRIVED },
  { value: 'IN_SERVICE', label: STATUS_LABELS.IN_SERVICE },
  { value: 'COMPLETED', label: '已完工待确认' },
  { value: 'EXCEPTION', label: STATUS_LABELS.EXCEPTION },
  { value: 'CONFIRMED', label: STATUS_LABELS.CONFIRMED },
]

const orders = ref<ServiceOrder[]>([])
const statusFilter = ref<OrderStatus | ''>('')
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    orders.value = await orderApi.list(statusFilter.value || undefined)
  } catch (err) {
    toastError(err)
  } finally {
    loading.value = false
    uni.stopPullDownRefresh()
  }
}

function pickFilter(value: OrderStatus | '') {
  statusFilter.value = value
  load()
}

function open(order: ServiceOrder) {
  uni.navigateTo({ url: `/pages/technician/order-detail?id=${order.id}` })
}

onShow(() => {
  if (guardRole('TECHNICIAN')) load()
})
onPullDownRefresh(load)
</script>

<template>
  <view class="page">
    <AppNav />

    <scroll-view scroll-x class="filter-scroll">
      <view class="chips filter-chips">
        <text
          v-for="f in filters"
          :key="f.value || 'ALL'"
          class="chip"
          :class="{ 'chip-active': statusFilter === f.value }"
          @click="pickFilter(f.value)"
        >
          {{ f.label }}
        </text>
      </view>
    </scroll-view>

    <view v-if="!loading && orders.length === 0" class="empty">
      暂无派给你的订单（新订单需调度员在管理端派单）
    </view>
    <OrderCard v-for="o in orders" :key="o.id" :order="o" @tap="open" />
  </view>
</template>

<style scoped>
.filter-scroll {
  margin-bottom: 24rpx;
  white-space: nowrap;
}
.filter-chips {
  flex-wrap: nowrap;
}
.filter-chips .chip {
  flex-shrink: 0;
}
</style>

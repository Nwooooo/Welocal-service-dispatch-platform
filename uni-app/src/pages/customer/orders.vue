<script setup lang="ts">
import { ref } from 'vue'
import { onPullDownRefresh, onShow } from '@dcloudio/uni-app'
import { orderApi } from '../../api'
import type { OrderStatus, ServiceOrder } from '../../api/types'
import OrderCard from '../../components/OrderCard.vue'
import { guardRole } from '../../store/auth'
import { STATUS_LABELS, toastError } from '../../utils/format'

const filters: { value: OrderStatus | ''; label: string }[] = [
  { value: '', label: '全部' },
  ...(Object.entries(STATUS_LABELS) as [OrderStatus, string][]).map(([value, label]) => ({
    value,
    label,
  })),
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
  uni.navigateTo({ url: `/pages/customer/order-detail?id=${order.id}` })
}

onShow(() => {
  if (guardRole('CUSTOMER')) load()
})
onPullDownRefresh(load)
</script>

<template>
  <view class="page">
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

    <view v-if="!loading && orders.length === 0" class="empty">暂无订单</view>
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

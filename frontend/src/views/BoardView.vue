<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { api } from '../api/client'
import type { OrderStatus, ServiceOrder } from '../api/types'
import { STATUS_LABELS, formatTime, money } from '../api/types'
import OrderDetailDrawer from './OrderDetailDrawer.vue'

const orders = ref<ServiceOrder[]>([])
const loading = ref(false)
const selected = ref<ServiceOrder | null>(null)
const drawerOpen = ref(false)

const columns: OrderStatus[] = [
  'PENDING_DISPATCH', 'ASSIGNED', 'ACCEPTED', 'EN_ROUTE',
  'ARRIVED', 'IN_SERVICE', 'COMPLETED', 'EXCEPTION',
]

const grouped = computed(() =>
  columns.map((status) => ({
    status,
    label: STATUS_LABELS[status],
    items: orders.value.filter((o) => o.status === status),
  })),
)

const stats = computed(() => ({
  total: orders.value.length,
  pending: orders.value.filter((o) => o.status === 'PENDING_DISPATCH').length,
  active: orders.value.filter((o) =>
    ['ASSIGNED', 'ACCEPTED', 'EN_ROUTE', 'ARRIVED', 'IN_SERVICE'].includes(o.status)).length,
  confirmedAmount: orders.value
    .filter((o) => o.status === 'CONFIRMED')
    .reduce((sum, o) => sum + Number(o.totalAmount), 0),
}))

async function load() {
  loading.value = true
  try {
    orders.value = await api.get<ServiceOrder[]>('/orders')
    if (selected.value) {
      selected.value = orders.value.find((o) => o.id === selected.value!.id) ?? selected.value
    }
  } finally {
    loading.value = false
  }
}

function open(order: ServiceOrder) {
  selected.value = order
  drawerOpen.value = true
}

onMounted(load)
</script>

<template>
  <div v-loading="loading">
    <el-row :gutter="16" class="stats">
      <el-col :span="6"><el-card><el-statistic title="订单总数" :value="stats.total" /></el-card></el-col>
      <el-col :span="6"><el-card><el-statistic title="待派单" :value="stats.pending" /></el-card></el-col>
      <el-col :span="6"><el-card><el-statistic title="履约中" :value="stats.active" /></el-card></el-col>
      <el-col :span="6">
        <el-card><el-statistic title="已完成金额" :value="stats.confirmedAmount" prefix="¥" :precision="2" /></el-card>
      </el-col>
    </el-row>

    <div class="board">
      <div v-for="col in grouped" :key="col.status" class="column">
        <div class="column-head">{{ col.label }} <el-tag size="small">{{ col.items.length }}</el-tag></div>
        <el-card
          v-for="order in col.items"
          :key="order.id"
          class="order-card"
          shadow="hover"
          @click="open(order)"
        >
          <div class="order-title">{{ order.serviceName }}</div>
          <div class="muted">{{ order.orderNo }}</div>
          <div>{{ formatTime(order.scheduledStart) }} · {{ order.regionCode }}</div>
          <div>
            {{ money(order.totalAmount) }}
            <el-tag v-if="order.urgent" type="danger" size="small">加急</el-tag>
            <span class="muted">师傅 {{ order.technicianId ?? '—' }}</span>
          </div>
        </el-card>
        <el-empty v-if="col.items.length === 0" description="空" :image-size="48" />
      </div>
    </div>

    <OrderDetailDrawer v-model="drawerOpen" :order="selected" @changed="load" />
  </div>
</template>

<style scoped>
.stats { margin-bottom: 16px; }
.board { display: grid; grid-template-columns: repeat(8, minmax(180px, 1fr)); gap: 12px; overflow-x: auto; padding-bottom: 8px; }
.column { background: #eef1f5; border-radius: 8px; padding: 10px; min-height: 300px; }
.column-head { font-weight: 600; margin-bottom: 10px; display: flex; justify-content: space-between; }
.order-card { margin-bottom: 10px; cursor: pointer; font-size: 13px; display: grid; gap: 4px; }
.order-title { font-weight: 600; }
.muted { color: #909399; font-size: 12px; }
</style>

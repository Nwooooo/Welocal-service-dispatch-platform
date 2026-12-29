<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api/client'
import type { OrderStatusLog, ServiceOrder, TechnicianView } from '../api/types'
import { REGION_LABELS, STATUS_LABELS, formatTime, money } from '../api/types'
import { useAuthStore } from '../stores/auth'

const props = defineProps<{ modelValue: boolean; order: ServiceOrder | null }>()
const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'changed'): void
}>()

const auth = useAuthStore()
const timeline = ref<OrderStatusLog[]>([])
const technicians = ref<TechnicianView[]>([])
const assignTechId = ref<number | null>(null)
const busy = ref(false)

const order = computed(() => props.order)

watch(
  () => props.order?.id,
  async (id) => {
    if (!id) return
    timeline.value = await api.get<OrderStatusLog[]>(`/orders/${id}/timeline`)
    if (auth.canDispatch) {
      technicians.value = await api.get<TechnicianView[]>('/catalog/technicians')
    }
  },
)

async function run(action: () => Promise<unknown>, success: string) {
  busy.value = true
  try {
    await action()
    ElMessage.success(success)
    emit('changed')
    if (order.value) {
      timeline.value = await api.get<OrderStatusLog[]>(`/orders/${order.value.id}/timeline`)
    }
  } finally {
    busy.value = false
  }
}

const autoDispatch = () =>
  run(() => api.post(`/orders/${order.value!.id}/auto-dispatch`), '自动派单完成')

const manualAssign = () => {
  if (!assignTechId.value) return ElMessage.warning('先选择师傅')
  return run(
    () => api.post(`/orders/${order.value!.id}/assign`, { technicianId: assignTechId.value }),
    '已派单 / 改派',
  )
}

const techAction = (action: string) =>
  run(() => api.post(`/orders/${order.value!.id}/actions`, { action }), '状态已更新')

async function cancel() {
  const { value } = await ElMessageBox.prompt('取消原因', '取消订单', { inputValue: '客户改期' })
  await run(() => api.post(`/orders/${order.value!.id}/cancel`, { reason: value }), '订单已取消')
}

async function reschedule() {
  const { value } = await ElMessageBox.prompt('新时间（yyyy-MM-dd HH:mm）', '改约', {
    inputValue: formatTime(order.value!.scheduledStart),
  })
  const iso = value.replace(' ', 'T') + ':00'
  await run(() => api.post(`/orders/${order.value!.id}/reschedule`, { scheduledStart: iso }), '已改约')
}

async function confirm() {
  const { value } = await ElMessageBox.prompt('评分 1-5', '确认完成', { inputValue: '5' })
  await run(
    () => api.post(`/orders/${order.value!.id}/confirm`, { rating: Number(value), comment: '' }),
    '已确认完成',
  )
}

const technicianActions = computed(() => {
  if (!order.value || auth.role !== 'TECHNICIAN') return []
  const map: Record<string, [string, string][]> = {
    ASSIGNED: [['ACCEPT', '接单']],
    ACCEPTED: [['DEPART', '出发'], ['EXCEPTION', '异常上报']],
    EN_ROUTE: [['ARRIVE', '到达'], ['EXCEPTION', '异常上报']],
    ARRIVED: [['START', '开始服务'], ['EXCEPTION', '异常上报']],
    IN_SERVICE: [['COMPLETE', '完成服务'], ['EXCEPTION', '异常上报']],
  }
  return map[order.value.status] ?? []
})
</script>

<template>
  <el-drawer
    :model-value="modelValue"
    size="520px"
    title="订单详情 Order Detail"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <template v-if="order">
      <el-descriptions :column="2" border>
        <el-descriptions-item label="订单号">{{ order.orderNo }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag>{{ STATUS_LABELS[order.status] }} {{ order.status }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="服务">{{ order.serviceName }}</el-descriptions-item>
        <el-descriptions-item label="区域">{{ REGION_LABELS[order.regionCode] || order.regionCode }}</el-descriptions-item>
        <el-descriptions-item label="预约" :span="2">
          {{ formatTime(order.scheduledStart) }} ~ {{ formatTime(order.scheduledEnd) }}
          <el-tag v-if="order.urgent" type="danger" size="small">加急</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="地址" :span="2">{{ order.address }}</el-descriptions-item>
        <el-descriptions-item label="师傅ID">{{ order.technicianId ?? '未派单' }}</el-descriptions-item>
        <el-descriptions-item label="客户ID">{{ order.customerId }}</el-descriptions-item>
        <el-descriptions-item label="单价">{{ money(order.unitPrice) }}</el-descriptions-item>
        <el-descriptions-item label="加急费">{{ money(order.urgentFee) }}</el-descriptions-item>
        <el-descriptions-item label="优惠">-{{ money(order.discountAmount) }}</el-descriptions-item>
        <el-descriptions-item label="总价"><b>{{ money(order.totalAmount) }}</b></el-descriptions-item>
        <el-descriptions-item label="价格快照" :span="2">{{ order.pricingDetail }}</el-descriptions-item>
        <el-descriptions-item v-if="order.rating" label="评分" :span="2">
          {{ order.rating }} 分 {{ order.ratingComment || '' }}
        </el-descriptions-item>
      </el-descriptions>

      <div class="actions">
        <template v-if="auth.canDispatch && ['PENDING_DISPATCH', 'ASSIGNED', 'EXCEPTION'].includes(order.status)">
          <el-button type="primary" :loading="busy" @click="autoDispatch">自动派单</el-button>
          <el-select v-model="assignTechId" placeholder="选择师傅" style="width: 180px">
            <el-option
              v-for="t in technicians"
              :key="t.id"
              :label="`${t.displayName} · ${t.regionCode} · ${t.skills.join('/')}`"
              :value="t.id"
            />
          </el-select>
          <el-button :loading="busy" @click="manualAssign">手动派单/改派</el-button>
        </template>
        <el-button
          v-for="[action, label] in technicianActions"
          :key="action"
          type="primary"
          :loading="busy"
          @click="techAction(action)"
        >
          {{ label }}
        </el-button>
        <el-button
          v-if="auth.role === 'CUSTOMER' && order.status === 'COMPLETED'"
          type="success"
          :loading="busy"
          @click="confirm"
        >
          确认完成并评分
        </el-button>
        <el-button
          v-if="['PENDING_DISPATCH', 'ASSIGNED', 'ACCEPTED'].includes(order.status) && auth.role !== 'TECHNICIAN'"
          :loading="busy"
          @click="reschedule"
        >
          改约
        </el-button>
        <el-button
          v-if="!['CONFIRMED', 'CANCELLED', 'COMPLETED', 'IN_SERVICE'].includes(order.status) && auth.role !== 'TECHNICIAN'"
          type="danger"
          plain
          :loading="busy"
          @click="cancel"
        >
          取消订单
        </el-button>
      </div>

      <h3>状态流水 / 审计 Timeline</h3>
      <el-timeline>
        <el-timeline-item
          v-for="log in timeline"
          :key="log.id"
          :timestamp="formatTime(log.createdAt)"
        >
          {{ log.fromStatus || '—' }} → <b>{{ log.toStatus }}</b>
          <div class="muted">{{ log.operatorRole }} #{{ log.operatorId }} · {{ log.reason || '' }}</div>
        </el-timeline-item>
      </el-timeline>
    </template>
  </el-drawer>
</template>

<style scoped>
.actions { display: flex; flex-wrap: wrap; gap: 10px; margin: 18px 0; }
.muted { color: #909399; font-size: 12px; }
</style>

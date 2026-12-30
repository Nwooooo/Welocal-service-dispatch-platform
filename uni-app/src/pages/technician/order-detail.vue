<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import { orderApi } from '../../api'
import type {
  OrderConsumable,
  OrderStatusLog,
  ServiceOrder,
  TechnicianAction,
} from '../../api/types'
import OrderInfo from '../../components/OrderInfo.vue'
import { guardRole } from '../../store/auth'
import { TECHNICIAN_ACTIONS, toastError } from '../../utils/format'

const orderId = ref(0)
const order = ref<ServiceOrder | null>(null)
const timeline = ref<OrderStatusLog[]>([])
const consumables = ref<OrderConsumable[]>([])
const busy = ref(false)
const exceptionPanel = ref(false)
const exceptionReason = ref('')

const actions = computed(() =>
  order.value ? (TECHNICIAN_ACTIONS[order.value.status] ?? []) : [],
)

const consumableStatusLabel: Record<string, string> = {
  PLANNED: '待扣减',
  DEDUCTED: '已扣减',
  RESTORED: '已恢复',
}

async function load() {
  if (!orderId.value) return
  try {
    const [detail, logs, lines] = await Promise.all([
      orderApi.detail(orderId.value),
      orderApi.timeline(orderId.value),
      orderApi.consumables(orderId.value).catch(() => [] as OrderConsumable[]),
    ])
    order.value = detail
    timeline.value = logs
    consumables.value = lines
  } catch (err) {
    toastError(err)
  }
}

async function doAction(action: TechnicianAction, reason?: string) {
  busy.value = true
  try {
    order.value = await orderApi.technicianAction(orderId.value, action, reason)
    exceptionPanel.value = false
    exceptionReason.value = ''
    uni.showToast({ title: '状态已更新', icon: 'success' })
    await load()
  } catch (err) {
    toastError(err)
    load()
  } finally {
    busy.value = false
  }
}

function onActionTap(action: TechnicianAction) {
  if (action === 'EXCEPTION') {
    exceptionPanel.value = true
    return
  }
  doAction(action)
}

function submitException() {
  if (!exceptionReason.value.trim()) {
    uni.showToast({ title: '请填写异常原因', icon: 'none' })
    return
  }
  doAction('EXCEPTION', exceptionReason.value.trim())
}

onLoad((query) => {
  orderId.value = Number(query?.id)
})
onShow(() => {
  if (guardRole('TECHNICIAN')) load()
})
</script>

<template>
  <view class="page">
    <view v-if="!order" class="empty">加载中…</view>
    <template v-else>
      <OrderInfo :order="order" :timeline="timeline" />

      <view v-if="consumables.length > 0" class="card">
        <text class="card-title">耗材</text>
        <view v-for="line in consumables" :key="line.id" class="consumable-row">
          <text>耗材 #{{ line.consumableId }} × {{ line.qty }}</text>
          <text class="muted">{{ consumableStatusLabel[line.status] ?? line.status }}</text>
        </view>
        <text class="muted note">接口只返回耗材 ID 与数量，无名称字段。</text>
      </view>

      <view v-if="actions.length > 0" class="card">
        <view class="actions">
          <button
            v-for="a in actions"
            :key="a.action"
            :class="a.danger ? 'btn-danger' : 'btn-primary'"
            class="action"
            :loading="busy"
            :disabled="busy"
            @click="onActionTap(a.action)"
          >
            {{ a.label }}
          </button>
        </view>

        <view v-if="exceptionPanel" class="panel">
          <text class="field-label">异常原因（必填，调度员据此改派或取消）</text>
          <input
            v-model="exceptionReason"
            class="field-input"
            placeholder="如：客户不在家 / 配件缺货"
          />
          <button
            class="btn-danger panel-btn"
            :loading="busy"
            :disabled="busy"
            @click="submitException"
          >
            提交异常上报
          </button>
        </view>
      </view>

      <view v-else class="card">
        <text class="muted">
          {{
            order.status === 'COMPLETED'
              ? '已完工，等待客户确认。'
              : order.status === 'EXCEPTION'
                ? '已上报异常，等待调度员改派或取消。'
                : '当前状态无可执行动作。'
          }}
        </text>
      </view>
    </template>
  </view>
</template>

<style scoped>
.card-title {
  display: block;
  font-weight: 600;
  margin-bottom: 8rpx;
}
.consumable-row {
  display: flex;
  justify-content: space-between;
  padding: 12rpx 0;
  border-bottom: 1rpx solid #eef2f5;
  font-size: 27rpx;
}
.note {
  display: block;
  margin-top: 12rpx;
}
.actions {
  display: flex;
  gap: 20rpx;
}
.action {
  flex: 1;
  margin: 0;
  font-size: 30rpx;
}
.panel {
  margin-top: 12rpx;
}
.panel-btn {
  margin-top: 28rpx;
}
</style>

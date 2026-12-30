<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import { orderApi } from '../../api'
import type { OrderStatusLog, ServiceOrder } from '../../api/types'
import OrderInfo from '../../components/OrderInfo.vue'
import { guardRole } from '../../store/auth'
import {
  CANCELLABLE,
  RESCHEDULABLE,
  datePart,
  timePart,
  toastError,
} from '../../utils/format'

const orderId = ref(0)
const order = ref<ServiceOrder | null>(null)
const timeline = ref<OrderStatusLog[]>([])
const busy = ref(false)

// Inline panels instead of modal prompts (editable showModal is not
// portable across H5 / mp-weixin).
const panel = ref<'' | 'confirm' | 'cancel' | 'reschedule'>('')
const rating = ref(5)
const comment = ref('')
const cancelReason = ref('')
const reschedule = reactive({ date: '', time: '' })

const canConfirm = computed(() => order.value?.status === 'COMPLETED')
const canCancel = computed(() => !!order.value && CANCELLABLE.includes(order.value.status))
const canReschedule = computed(
  () => !!order.value && RESCHEDULABLE.includes(order.value.status),
)

async function load() {
  if (!orderId.value) return
  try {
    const [detail, logs] = await Promise.all([
      orderApi.detail(orderId.value),
      orderApi.timeline(orderId.value),
    ])
    order.value = detail
    timeline.value = logs
    const start = new Date(detail.scheduledStart.replace(' ', 'T'))
    if (!Number.isNaN(start.getTime())) {
      reschedule.date = datePart(start)
      reschedule.time = timePart(start)
    }
  } catch (err) {
    toastError(err)
  }
}

async function run(action: () => Promise<ServiceOrder>, success: string) {
  busy.value = true
  try {
    order.value = await action()
    panel.value = ''
    uni.showToast({ title: success, icon: 'success' })
    timeline.value = await orderApi.timeline(orderId.value)
  } catch (err) {
    toastError(err)
    load()
  } finally {
    busy.value = false
  }
}

const doConfirm = () =>
  run(() => orderApi.confirm(orderId.value, rating.value, comment.value.trim() || undefined), '已确认完成')
const doCancel = () =>
  run(() => orderApi.cancel(orderId.value, cancelReason.value.trim() || undefined), '订单已取消')
const doReschedule = () =>
  run(
    () => orderApi.reschedule(orderId.value, `${reschedule.date}T${reschedule.time}:00`),
    '已改约',
  )

onLoad((query) => {
  orderId.value = Number(query?.id)
})
onShow(() => {
  if (guardRole('CUSTOMER')) load()
})
</script>

<template>
  <view class="page">
    <view v-if="!order" class="empty">加载中…</view>
    <template v-else>
      <OrderInfo :order="order" :timeline="timeline" />

      <view v-if="canConfirm || canCancel || canReschedule" class="card">
        <view class="actions">
          <button v-if="canConfirm" class="btn-primary action" @click="panel = 'confirm'">
            确认完成并评价
          </button>
          <button v-if="canReschedule" class="btn-plain action" @click="panel = 'reschedule'">
            改约
          </button>
          <button v-if="canCancel" class="btn-danger action" @click="panel = 'cancel'">
            取消订单
          </button>
        </view>

        <view v-if="panel === 'confirm'" class="panel">
          <text class="field-label">评分</text>
          <view class="stars">
            <text
              v-for="n in 5"
              :key="n"
              class="star"
              :class="{ 'star-on': n <= rating }"
              @click="rating = n"
            >
              ★
            </text>
            <text class="muted">{{ rating }} 分</text>
          </view>
          <text class="field-label">评价（可选）</text>
          <input v-model="comment" class="field-input" placeholder="说说这次服务" />
          <button class="btn-primary panel-btn" :loading="busy" :disabled="busy" @click="doConfirm">
            提交确认
          </button>
        </view>

        <view v-if="panel === 'reschedule'" class="panel">
          <text class="field-label">新的预约时间</text>
          <view class="datetime">
            <picker mode="date" :value="reschedule.date" @change="reschedule.date = $event.detail.value">
              <view class="field-input">{{ reschedule.date }}</view>
            </picker>
            <picker mode="time" :value="reschedule.time" @change="reschedule.time = $event.detail.value">
              <view class="field-input">{{ reschedule.time }}</view>
            </picker>
          </view>
          <button class="btn-primary panel-btn" :loading="busy" :disabled="busy" @click="doReschedule">
            确认改约
          </button>
        </view>

        <view v-if="panel === 'cancel'" class="panel">
          <text class="field-label">取消原因（可选）</text>
          <input v-model="cancelReason" class="field-input" placeholder="如：临时有事，改天再约" />
          <button class="btn-danger panel-btn" :loading="busy" :disabled="busy" @click="doCancel">
            确认取消订单
          </button>
        </view>
      </view>
    </template>
  </view>
</template>

<style scoped>
.actions {
  display: flex;
  flex-wrap: wrap;
  gap: 20rpx;
}
.action {
  flex: 1;
  min-width: 200rpx;
  margin: 0;
  font-size: 28rpx;
}
.panel {
  margin-top: 12rpx;
}
.panel-btn {
  margin-top: 28rpx;
}
.stars {
  display: flex;
  align-items: center;
  gap: 12rpx;
}
.star {
  font-size: 52rpx;
  color: #d5dde4;
  line-height: 1;
}
.star-on {
  color: #f5a623;
}
.datetime {
  display: flex;
  gap: 16rpx;
}
.datetime picker {
  flex: 1;
}
</style>

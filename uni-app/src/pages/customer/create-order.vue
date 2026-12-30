<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { catalogApi, orderApi } from '../../api'
import type { RegionPrice, ServiceItem } from '../../api/types'
import { guardRole } from '../../store/auth'
import { REGIONS, datePart, money, timePart, toastError } from '../../utils/format'

const service = ref<ServiceItem | null>(null)
const regionPrices = ref<RegionPrice[]>([])
const submitting = ref(false)

// One idempotency key per page entry: double-taps and retries after a
// network error replay the same key, so the backend returns the original
// order instead of creating a duplicate.
const idempotencyKey = `uniapp-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`

const tomorrow = new Date(Date.now() + 24 * 3600 * 1000)
tomorrow.setHours(10, 0, 0, 0)

const form = reactive({
  regionCode: 'BEILIN',
  address: '',
  date: datePart(tomorrow),
  time: timePart(tomorrow),
  urgent: false,
  couponCode: '',
  remark: '',
})

const regionIndex = computed(() =>
  Math.max(
    0,
    REGIONS.findIndex((r) => r.code === form.regionCode),
  ),
)

const unitPrice = computed(() => {
  if (!service.value) return 0
  const rp = regionPrices.value.find(
    (p) => p.serviceItemId === service.value!.id && p.regionCode === form.regionCode,
  )
  return rp ? rp.price : service.value.basePrice
})

/** Preview only — backend PricingService recomputes and freezes the snapshot. */
const previewTotal = computed(() => {
  const urgentFee = form.urgent ? Math.round(unitPrice.value * 0.3 * 100) / 100 : 0
  return unitPrice.value + urgentFee
})

function onRegionChange(e: { detail: { value: number } }) {
  form.regionCode = REGIONS[e.detail.value].code
}
function onDateChange(e: { detail: { value: string } }) {
  form.date = e.detail.value
}
function onTimeChange(e: { detail: { value: string } }) {
  form.time = e.detail.value
}

function onUrgentChange(e: Event) {
  // uni switch change payload is { detail: { value: boolean } }
  form.urgent = (e as unknown as { detail: { value: boolean } }).detail.value
}

async function submit() {
  if (!service.value) return
  if (!form.address.trim()) {
    uni.showToast({ title: '请填写服务地址', icon: 'none' })
    return
  }
  submitting.value = true
  try {
    const order = await orderApi.create(
      {
        // tenantId/customerId omitted: backend derives them from the JWT
        // for CUSTOMER accounts.
        serviceItemId: service.value.id,
        regionCode: form.regionCode,
        address: form.address.trim(),
        scheduledStart: `${form.date}T${form.time}:00`,
        urgent: form.urgent,
        couponCode: form.couponCode.trim() || null,
        remark: form.remark.trim() || null,
      },
      idempotencyKey,
    )
    uni.showToast({ title: '下单成功，等待派单', icon: 'success' })
    uni.redirectTo({ url: `/pages/customer/order-detail?id=${order.id}` })
  } catch (err) {
    toastError(err)
  } finally {
    submitting.value = false
  }
}

onLoad(async (query) => {
  if (!guardRole('CUSTOMER')) return
  const serviceItemId = Number(query?.serviceItemId)
  if (query?.regionCode) form.regionCode = String(query.regionCode)
  try {
    const [items, prices] = await Promise.all([catalogApi.services(), catalogApi.regionPrices()])
    regionPrices.value = prices
    service.value = items.find((s) => s.id === serviceItemId) ?? null
    if (!service.value) {
      uni.showToast({ title: '服务不存在或已下架', icon: 'none' })
    }
  } catch (err) {
    toastError(err)
  }
})
</script>

<template>
  <view class="page">
    <view v-if="service" class="card">
      <view class="row-between">
        <text class="service-name">{{ service.name }}</text>
        <text class="price">{{ money(unitPrice) }}</text>
      </view>
      <text class="muted">约 {{ service.durationMinutes }} 分钟</text>
    </view>

    <view class="card">
      <text class="field-label">服务区域</text>
      <picker :range="REGIONS" range-key="label" :value="regionIndex" @change="onRegionChange">
        <view class="field-input picker-value">{{ REGIONS[regionIndex].label }}（{{ form.regionCode }}）</view>
      </picker>

      <text class="field-label">服务地址</text>
      <input v-model="form.address" class="field-input" placeholder="如：碑林区某某小区 1 号楼 101" />

      <text class="field-label">预约时间</text>
      <view class="datetime">
        <picker mode="date" :value="form.date" @change="onDateChange">
          <view class="field-input picker-value">{{ form.date }}</view>
        </picker>
        <picker mode="time" :value="form.time" @change="onTimeChange">
          <view class="field-input picker-value">{{ form.time }}</view>
        </picker>
      </view>

      <view class="row-between switch-row">
        <text>加急（+30% 加急费）</text>
        <switch :checked="form.urgent" color="#2c5f7c" @change="onUrgentChange" />
      </view>

      <text class="field-label">优惠券码（可选）</text>
      <input v-model="form.couponCode" class="field-input" placeholder="如 WELCOME20，无则留空" />

      <text class="field-label">备注（可选）</text>
      <input v-model="form.remark" class="field-input" placeholder="给师傅的说明" />
    </view>

    <view class="card summary">
      <view class="row-between">
        <text class="muted">预估金额（优惠券抵扣以提交后为准）</text>
        <text class="price">{{ money(previewTotal) }}</text>
      </view>
      <button
        class="btn-primary submit"
        :loading="submitting"
        :disabled="submitting || !service"
        @click="submit"
      >
        提交订单
      </button>
      <text class="muted note">提交后生成待派单订单，价格快照即冻结；本演示不含在线支付。</text>
    </view>
  </view>
</template>

<style scoped>
.service-name {
  font-size: 32rpx;
  font-weight: 600;
}
.price {
  font-size: 34rpx;
  font-weight: 700;
  color: #2c5f7c;
}
.picker-value {
  line-height: 1.4;
}
.datetime {
  display: flex;
  gap: 16rpx;
}
.datetime picker {
  flex: 1;
}
.switch-row {
  margin-top: 32rpx;
}
.submit {
  margin-top: 28rpx;
}
.note {
  display: block;
  margin-top: 16rpx;
  line-height: 1.6;
}
</style>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onPullDownRefresh, onShow } from '@dcloudio/uni-app'
import { catalogApi } from '../../api'
import type { RegionPrice, ServiceCategory, ServiceItem } from '../../api/types'
import AppNav from '../../components/AppNav.vue'
import { guardRole } from '../../store/auth'
import { REGIONS, money, toastError } from '../../utils/format'

const categories = ref<ServiceCategory[]>([])
const services = ref<ServiceItem[]>([])
const regionPrices = ref<RegionPrice[]>([])
const regionCode = ref<string>('BEILIN')
const categoryId = ref<number | null>(null)
const loading = ref(false)

const visibleServices = computed(() =>
  services.value.filter(
    (s) => s.status === 'ON_SALE' && (categoryId.value === null || s.categoryId === categoryId.value),
  ),
)

/** Region price wins over base price — same rule as backend PricingService. */
function priceOf(service: ServiceItem): { amount: number; isRegionPrice: boolean } {
  const rp = regionPrices.value.find(
    (p) => p.serviceItemId === service.id && p.regionCode === regionCode.value,
  )
  return rp
    ? { amount: rp.price, isRegionPrice: true }
    : { amount: service.basePrice, isRegionPrice: false }
}

async function load() {
  loading.value = true
  try {
    const [cats, items, prices] = await Promise.all([
      catalogApi.categories(),
      catalogApi.services(),
      catalogApi.regionPrices(),
    ])
    categories.value = cats
    services.value = items
    regionPrices.value = prices
  } catch (err) {
    toastError(err)
  } finally {
    loading.value = false
    uni.stopPullDownRefresh()
  }
}

function order(service: ServiceItem) {
  uni.navigateTo({
    url: `/pages/customer/create-order?serviceItemId=${service.id}&regionCode=${regionCode.value}`,
  })
}

onShow(() => {
  if (guardRole('CUSTOMER')) load()
})
onPullDownRefresh(load)
</script>

<template>
  <view class="page">
    <AppNav />

    <text class="section-title">服务区域</text>
    <view class="chips">
      <text
        v-for="r in REGIONS"
        :key="r.code"
        class="chip"
        :class="{ 'chip-active': regionCode === r.code }"
        @click="regionCode = r.code"
      >
        {{ r.label }}
      </text>
    </view>

    <text class="section-title">分类</text>
    <view class="chips">
      <text class="chip" :class="{ 'chip-active': categoryId === null }" @click="categoryId = null">
        全部
      </text>
      <text
        v-for="c in categories"
        :key="c.id"
        class="chip"
        :class="{ 'chip-active': categoryId === c.id }"
        @click="categoryId = c.id"
      >
        {{ c.name }}
      </text>
    </view>

    <view v-if="!loading && visibleServices.length === 0" class="empty">暂无在售服务</view>

    <view v-for="s in visibleServices" :key="s.id" class="card service">
      <view class="row-between">
        <text class="service-name">{{ s.name }}</text>
        <text class="price">{{ money(priceOf(s).amount) }}</text>
      </view>
      <view class="row-between meta">
        <text class="muted">
          约 {{ s.durationMinutes }} 分钟 ·
          {{ priceOf(s).isRegionPrice ? '区域价' : '基础价（该区域无区域价）' }}
        </text>
        <button class="btn-primary order-btn" @click="order(s)">下单</button>
      </view>
    </view>

    <text class="muted footnote">
      价格为下单时冻结的快照价：区域价优先于基础价，加急 +30%，优惠券在下单页填写。最终金额以订单详情为准。
    </text>
  </view>
</template>

<style scoped>
.section-title {
  display: block;
  font-weight: 600;
  margin: 8rpx 0 16rpx;
}
.chips {
  margin-bottom: 28rpx;
}
.service-name {
  font-size: 32rpx;
  font-weight: 600;
}
.price {
  font-size: 34rpx;
  font-weight: 700;
  color: #2c5f7c;
}
.meta {
  margin-top: 16rpx;
}
.order-btn {
  font-size: 28rpx;
  line-height: 2.2;
  padding: 0 44rpx;
  margin: 0;
}
.footnote {
  display: block;
  line-height: 1.6;
  margin-top: 8rpx;
}
</style>

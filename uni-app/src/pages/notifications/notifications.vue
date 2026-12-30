<script setup lang="ts">
import { ref } from 'vue'
import { onPullDownRefresh, onShow } from '@dcloudio/uni-app'
import { notificationApi } from '../../api'
import type { NotificationItem } from '../../api/types'
import { isLoggedIn } from '../../store/auth'
import { formatTime, toastError } from '../../utils/format'

const items = ref<NotificationItem[]>([])
const unread = ref(0)
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    const data = await notificationApi.list()
    items.value = data.items
    unread.value = data.unread
  } catch (err) {
    toastError(err)
  } finally {
    loading.value = false
    uni.stopPullDownRefresh()
  }
}

async function readAll() {
  try {
    await notificationApi.readAll()
    await load()
    uni.showToast({ title: '已全部标为已读', icon: 'success' })
  } catch (err) {
    toastError(err)
  }
}

onShow(() => {
  if (!isLoggedIn()) {
    uni.reLaunch({ url: '/pages/login/login' })
    return
  }
  load()
})
onPullDownRefresh(load)
</script>

<template>
  <view class="page">
    <view class="row-between head">
      <text class="muted">未读 {{ unread }} 条（最多显示最近 50 条）</text>
      <button v-if="unread > 0" class="btn-plain read-all" @click="readAll">全部已读</button>
    </view>

    <view v-if="!loading && items.length === 0" class="empty">暂无通知</view>

    <view v-for="n in items" :key="n.id" class="card notice">
      <view class="row-between">
        <text class="notice-title">
          <text v-if="!n.readFlag" class="dot" />{{ n.title }}
        </text>
        <text class="muted">{{ formatTime(n.createdAt) }}</text>
      </view>
      <text class="notice-content">{{ n.content }}</text>
    </view>
  </view>
</template>

<style scoped>
.head {
  margin-bottom: 24rpx;
}
.read-all {
  font-size: 24rpx;
  line-height: 2;
  padding: 0 24rpx;
  margin: 0;
}
.notice-title {
  font-weight: 600;
}
.dot {
  display: inline-block;
  width: 14rpx;
  height: 14rpx;
  border-radius: 50%;
  background: #c0392b;
  margin-right: 12rpx;
}
.notice-content {
  display: block;
  margin-top: 12rpx;
  color: #475669;
  font-size: 26rpx;
  line-height: 1.6;
}
</style>

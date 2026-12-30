<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { notificationApi } from '../api'
import { authState, homePageForRole, isCustomer, logout } from '../store/auth'

const unread = ref(0)

onMounted(async () => {
  try {
    const data = await notificationApi.list()
    unread.value = data.unread
  } catch {
    /* unread badge is best-effort */
  }
})

function goHome() {
  const home = homePageForRole(authState.user?.role)
  if (home) uni.reLaunch({ url: home })
}

function goOrders() {
  uni.navigateTo({ url: '/pages/customer/orders' })
}

function goNotifications() {
  uni.navigateTo({ url: '/pages/notifications/notifications' })
}

function doLogout() {
  uni.showModal({
    title: '退出登录',
    content: '确定要退出当前账号吗？',
    success: (res) => {
      if (!res.confirm) return
      logout()
      uni.reLaunch({ url: '/pages/login/login' })
    },
  })
}
</script>

<template>
  <view class="nav">
    <view class="nav-user" @click="goHome">
      <text class="nav-name">{{ authState.user?.displayName || authState.user?.username }}</text>
      <text class="nav-role">{{ isCustomer() ? '客户' : '师傅' }}</text>
    </view>
    <view class="nav-actions">
      <text v-if="isCustomer()" class="nav-link" @click="goOrders">我的订单</text>
      <view class="nav-link-wrap" @click="goNotifications">
        <text class="nav-link">通知</text>
        <text v-if="unread > 0" class="badge">{{ unread > 99 ? '99+' : unread }}</text>
      </view>
      <text class="nav-link" @click="doLogout">退出</text>
    </view>
  </view>
</template>

<style scoped>
.nav {
  display: flex;
  justify-content: space-between;
  align-items: center;
  background: #fff;
  border-radius: 16rpx;
  padding: 20rpx 28rpx;
  margin-bottom: 24rpx;
  box-shadow: 0 2rpx 12rpx rgba(31, 45, 61, 0.06);
}
.nav-name {
  font-weight: 600;
  margin-right: 12rpx;
}
.nav-role {
  color: #8492a6;
  font-size: 24rpx;
}
.nav-actions {
  display: flex;
  align-items: center;
  gap: 32rpx;
}
.nav-link {
  color: #2c5f7c;
  font-size: 28rpx;
}
.nav-link-wrap {
  position: relative;
}
.badge {
  position: absolute;
  top: -14rpx;
  right: -28rpx;
  background: #c0392b;
  color: #fff;
  font-size: 20rpx;
  line-height: 1;
  padding: 4rpx 10rpx;
  border-radius: 999rpx;
}
</style>

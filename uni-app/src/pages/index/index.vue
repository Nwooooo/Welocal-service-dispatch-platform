<script setup lang="ts">
import { onShow } from '@dcloudio/uni-app'
import { authState, homePageForRole, isLoggedIn, logout } from '../../store/auth'

// Entry page: route by stored session + role.
onShow(() => {
  if (!isLoggedIn()) {
    uni.reLaunch({ url: '/pages/login/login' })
    return
  }
  const home = homePageForRole(authState.user?.role)
  if (home) {
    uni.reLaunch({ url: home })
  } else {
    // Dispatch/admin roles use the web admin; don't strand them here.
    logout()
    uni.reLaunch({ url: '/pages/login/login' })
  }
})
</script>

<template>
  <view class="page">
    <view class="empty">正在进入…</view>
  </view>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { API_BASE_URL } from '../../config'
import { homePageForRole, login, logout } from '../../store/auth'
import { toastError } from '../../utils/format'

const form = reactive({ username: '', password: '' })
const loading = ref(false)

// Demo accounts seeded by DemoDataInitializer; password is demo1234 for all.
// This client serves customer + technician; dispatcher/admin roles use the
// web admin (frontend/).
const demoAccounts = [
  { username: 'customer1', label: '客户 customer1' },
  { username: 'tech1', label: '师傅 tech1' },
]

function pick(username: string) {
  form.username = username
  form.password = 'demo1234'
}

async function submit() {
  if (!form.username.trim() || !form.password) {
    uni.showToast({ title: '请输入账号和密码', icon: 'none' })
    return
  }
  loading.value = true
  try {
    const result = await login(form.username.trim(), form.password)
    const home = homePageForRole(result.role)
    if (!home) {
      logout()
      uni.showModal({
        title: '该角色请使用管理端',
        content: `账号 ${result.username} 的角色是 ${result.role}，移动端只支持客户（CUSTOMER）和师傅（TECHNICIAN），调度/管理员请使用 Web 管理端。`,
        showCancel: false,
      })
      return
    }
    uni.showToast({ title: '登录成功', icon: 'success' })
    uni.reLaunch({ url: home })
  } catch (err) {
    toastError(err)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <view class="page">
    <view class="hero">
      <text class="title">本地生活派单</text>
      <text class="subtitle">客户下单 · 师傅履约</text>
    </view>

    <view class="card">
      <text class="field-label">账号</text>
      <input v-model="form.username" class="field-input" placeholder="请输入账号" />
      <text class="field-label">密码</text>
      <input v-model="form.password" class="field-input" password placeholder="请输入密码" />
      <button class="btn-primary submit" :loading="loading" :disabled="loading" @click="submit">
        登录
      </button>

      <view class="divider">演示账号（密码均为 demo1234，点击填充）</view>
      <view class="chips">
        <text v-for="a in demoAccounts" :key="a.username" class="chip" @click="pick(a.username)">
          {{ a.label }}
        </text>
      </view>
      <text class="muted note">调度员 / 管理员账号（dispatcher1、platform 等）请使用 Web 管理端。</text>
    </view>

    <text class="muted backend">后端：{{ API_BASE_URL }}</text>
  </view>
</template>

<style scoped>
.hero {
  padding: 80rpx 8rpx 40rpx;
}
.title {
  display: block;
  font-size: 52rpx;
  font-weight: 700;
  color: #1f2d3d;
}
.subtitle {
  display: block;
  margin-top: 12rpx;
  color: #8492a6;
  font-size: 28rpx;
}
.submit {
  margin-top: 40rpx;
}
.divider {
  margin: 44rpx 0 20rpx;
  color: #8492a6;
  font-size: 24rpx;
  text-align: center;
}
.note {
  display: block;
  margin-top: 24rpx;
}
.backend {
  display: block;
  text-align: center;
  margin-top: 16rpx;
}
</style>

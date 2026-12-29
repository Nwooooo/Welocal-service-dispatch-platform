<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const router = useRouter()
const loading = ref(false)
const form = reactive({ username: 'dispatcher1', password: 'demo1234' })

const demoAccounts = [
  ['platform', '平台管理员 Platform Admin'],
  ['merchant1', '商户管理员 Merchant Admin'],
  ['dispatcher1', '调度员 Dispatcher'],
  ['tech1', '师傅 Technician'],
  ['customer1', '客户 Customer'],
  ['dispatcher2', '商户二调度员（租户隔离演示）'],
]

async function submit() {
  loading.value = true
  try {
    await auth.login(form.username, form.password)
    ElMessage.success('登录成功')
    router.push('/board')
  } finally {
    loading.value = false
  }
}

function pick(username: string) {
  form.username = username
  form.password = 'demo1234'
}
</script>

<template>
  <div class="login-wrap">
    <el-card class="login-card">
      <h1>Local Service Dispatch Platform</h1>
      <p class="sub">本地生活派单平台 · 订单 / 定价快照 / 派单 / 履约 / 对账</p>
      <el-form :model="form" label-width="72px" @submit.prevent="submit">
        <el-form-item label="账号">
          <el-input v-model="form.username" autocomplete="username" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="form.password" type="password" show-password autocomplete="current-password" />
        </el-form-item>
        <el-button type="primary" class="full" :loading="loading" @click="submit">登录</el-button>
      </el-form>
      <el-divider>演示账号（密码均为 demo1234）</el-divider>
      <div class="accounts">
        <el-button v-for="[username, label] in demoAccounts" :key="username" text @click="pick(username)">
          {{ username }} · {{ label }}
        </el-button>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.login-wrap { min-height: 100vh; display: grid; place-items: center; background: linear-gradient(135deg, #1f2d3d, #2c5f7c); padding: 24px; }
.login-card { width: min(480px, 100%); }
h1 { font-size: 22px; margin: 4px 0; }
.sub { color: #606266; margin: 0 0 20px; }
.full { width: 100%; }
.accounts { display: grid; justify-items: start; }
</style>

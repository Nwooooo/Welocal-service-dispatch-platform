<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api } from './api/client'
import type { NotificationItem } from './api/types'
import { formatTime } from './api/types'
import { useAuthStore } from './stores/auth'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const notifications = ref<NotificationItem[]>([])
const unread = ref(0)
const drawerOpen = ref(false)

const menu = computed(() => {
  const items = [
    { path: '/board', label: '派单看板 Board' },
    { path: '/orders', label: '订单 Orders' },
    { path: '/catalog', label: '服务与定价 Catalog' },
    { path: '/technicians', label: '师傅 Technicians' },
  ]
  if (auth.canSettle) items.push({ path: '/settlements', label: '对账报表 Settlement' })
  return items
})

async function loadNotifications() {
  if (!auth.isLoggedIn) return
  try {
    const data = await api.get<{ items: NotificationItem[]; unread: number }>('/notifications')
    notifications.value = data.items
    unread.value = data.unread
  } catch {
    /* notifications are best-effort in the shell */
  }
}

async function openNotifications() {
  drawerOpen.value = true
  await loadNotifications()
  if (unread.value > 0) {
    await api.post('/notifications/read-all')
    unread.value = 0
  }
}

async function resetDemo() {
  await api.post('/admin/demo/reset')
  ElMessage.success('演示数据已重置')
  await loadNotifications()
  router.go(0)
}

function logout() {
  auth.logout()
  router.push('/login')
}

watch(() => route.path, loadNotifications)
onMounted(loadNotifications)
</script>

<template>
  <router-view v-if="route.path === '/login'" />
  <el-container v-else class="shell">
    <el-aside width="220px" class="aside">
      <div class="brand">
        <div class="brand-title">Local Service Dispatch</div>
        <div class="brand-sub">本地生活派单平台</div>
      </div>
      <el-menu :default-active="route.path" router class="menu">
        <el-menu-item v-for="item in menu" :key="item.path" :index="item.path">
          {{ item.label }}
        </el-menu-item>
      </el-menu>
      <div class="aside-foot">
        <div>{{ auth.user?.displayName }}</div>
        <el-tag size="small">{{ auth.user?.role }}</el-tag>
        <div class="muted">tenant #{{ auth.user?.tenantId }}</div>
      </div>
    </el-aside>
    <el-container>
      <el-header class="header">
        <span class="header-title">{{ route.meta.title || 'Dispatch' }}</span>
        <div class="header-actions">
          <el-badge :value="unread" :hidden="unread === 0">
            <el-button @click="openNotifications">通知</el-button>
          </el-badge>
          <el-button v-if="auth.role === 'PLATFORM_ADMIN'" type="warning" plain @click="resetDemo">
            重置演示数据
          </el-button>
          <el-button @click="logout">退出</el-button>
        </div>
      </el-header>
      <el-main>
        <router-view />
      </el-main>
    </el-container>
    <el-drawer v-model="drawerOpen" title="站内通知 Notifications" size="380px">
      <el-empty v-if="notifications.length === 0" description="暂无通知" />
      <div v-for="n in notifications" :key="n.id" class="notice">
        <div class="notice-title">{{ n.title }}</div>
        <div>{{ n.content }}</div>
        <div class="muted">{{ formatTime(n.createdAt) }}</div>
      </div>
    </el-drawer>
  </el-container>
</template>

<style>
body { margin: 0; font-family: -apple-system, 'Segoe UI', 'PingFang SC', 'Microsoft YaHei', sans-serif; background: #f5f7fa; }
.shell { min-height: 100vh; }
.aside { background: #1f2d3d; color: #fff; display: flex; flex-direction: column; }
.brand { padding: 20px 16px 12px; }
.brand-title { font-weight: 700; font-size: 17px; line-height: 1.3; }
.brand-sub { color: #a8b8c8; font-size: 13px; margin-top: 4px; }
.menu { background: transparent; border-right: none; flex: 1; }
.menu .el-menu-item { color: #cfdce8; }
.menu .el-menu-item.is-active { color: #fff; background: #2c4258; }
.aside-foot { padding: 16px; border-top: 1px solid #2c4258; display: grid; gap: 6px; justify-items: start; }
.header { background: #fff; display: flex; align-items: center; justify-content: space-between; border-bottom: 1px solid #e4e7ed; }
.header-title { font-weight: 600; font-size: 16px; }
.header-actions { display: flex; gap: 10px; align-items: center; }
.muted { color: #909399; font-size: 12px; }
.notice { padding: 12px 0; border-bottom: 1px solid #ebeef5; display: grid; gap: 4px; }
.notice-title { font-weight: 600; }
</style>

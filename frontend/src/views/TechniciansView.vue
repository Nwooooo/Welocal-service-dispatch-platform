<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { api } from '../api/client'
import type { TechnicianView } from '../api/types'
import { REGION_LABELS } from '../api/types'

const technicians = ref<TechnicianView[]>([])
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    technicians.value = await api.get<TechnicianView[]>('/catalog/technicians')
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <el-card v-loading="loading">
    <template #header>
      师傅 Technicians
      <span class="muted">自动派单规则：区域 + 技能硬过滤 → 时间冲突排除 → 负载最低优先 → 评分兜底</span>
    </template>
    <el-table :data="technicians" stripe>
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="displayName" label="姓名" min-width="180" />
      <el-table-column label="服务区域" width="170">
        <template #default="{ row }">{{ REGION_LABELS[row.regionCode] || row.regionCode }}</template>
      </el-table-column>
      <el-table-column label="技能" min-width="220">
        <template #default="{ row }">
          <el-tag v-for="skill in row.skills" :key="skill" class="skill">{{ skill }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="rating" label="评分" width="90" />
      <el-table-column prop="status" label="状态" width="130" />
    </el-table>
  </el-card>
</template>

<style scoped>
.muted { color: #909399; font-size: 12px; margin-left: 12px; }
.skill { margin-right: 6px; }
</style>

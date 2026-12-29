<script setup lang="ts">
import { nextTick, onMounted, reactive, ref } from 'vue'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import type { SettlementLine, SettlementStatement, TechnicianIncome } from '../api/types'
import { formatTime, money } from '../api/types'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const statements = ref<SettlementStatement[]>([])
const lines = ref<SettlementLine[]>([])
const incomes = ref<TechnicianIncome[]>([])
const selectedId = ref<number | null>(null)
const loading = ref(false)
const chartRef = ref<HTMLDivElement | null>(null)
let chart: echarts.ECharts | null = null

const form = reactive({
  periodStart: new Date(Date.now() - 30 * 24 * 3600 * 1000).toISOString().slice(0, 19),
  periodEnd: new Date(Date.now() + 24 * 3600 * 1000).toISOString().slice(0, 19),
  tenantId: undefined as number | undefined,
})

async function load() {
  loading.value = true
  try {
    statements.value = await api.get<SettlementStatement[]>('/settlements')
    if (statements.value.length > 0 && selectedId.value === null) {
      await select(statements.value[0].id)
    }
  } finally {
    loading.value = false
  }
}

async function generate() {
  const statement = await api.post<SettlementStatement>('/settlements/generate', {
    periodStart: form.periodStart,
    periodEnd: form.periodEnd,
    tenantId: auth.role === 'PLATFORM_ADMIN' ? form.tenantId : undefined,
  })
  ElMessage.success(`对账单已生成：${statement.orderCount} 单，流水 ${money(statement.grossAmount)}`)
  selectedId.value = statement.id
  await load()
  await select(statement.id)
}

async function select(id: number) {
  selectedId.value = id
  const detail = await api.get<{ lines: SettlementLine[]; technicianIncome: TechnicianIncome[] }>(
    `/settlements/${id}`,
  )
  lines.value = detail.lines
  incomes.value = detail.technicianIncome
  await nextTick()
  renderChart()
}

function renderChart() {
  if (!chartRef.value) return
  chart?.dispose()
  chart = echarts.init(chartRef.value)
  chart.setOption({
    title: { text: '师傅收入 Technician Income' },
    tooltip: { trigger: 'axis' },
    xAxis: { type: 'category', data: incomes.value.map((i) => `师傅 #${i.technicianId}`) },
    yAxis: { type: 'value' },
    series: [
      {
        type: 'bar',
        data: incomes.value.map((i) => Number(i.income)),
        itemStyle: { color: '#2c5f7c' },
      },
    ],
  })
}

async function exportExcel() {
  if (!selectedId.value) return
  await api.download(`/settlements/${selectedId.value}/export`, `settlement-${selectedId.value}.xlsx`)
}

onMounted(load)
</script>

<template>
  <div class="grid">
    <el-card v-loading="loading">
      <template #header>
        对账单 Settlement（只结算已确认订单，金额来自价格快照；平台费 10%，师傅收入为余数）
      </template>
      <el-form v-if="auth.role !== 'DISPATCHER'" :model="form" inline>
        <el-form-item label="开始">
          <el-date-picker v-model="form.periodStart" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" />
        </el-form-item>
        <el-form-item label="结束">
          <el-date-picker v-model="form.periodEnd" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" />
        </el-form-item>
        <el-form-item v-if="auth.role === 'PLATFORM_ADMIN'" label="商户ID">
          <el-input-number v-model="form.tenantId" :min="1" />
        </el-form-item>
        <el-button type="primary" @click="generate">生成对账单</el-button>
        <el-button :disabled="!selectedId" @click="exportExcel">导出 Excel</el-button>
      </el-form>

      <el-table :data="statements" stripe highlight-current-row @row-click="(row: SettlementStatement) => select(row.id)">
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column label="周期" min-width="300">
          <template #default="{ row }">{{ formatTime(row.periodStart) }} ~ {{ formatTime(row.periodEnd) }}</template>
        </el-table-column>
        <el-table-column prop="orderCount" label="订单数" width="90" />
        <el-table-column label="流水" width="130">
          <template #default="{ row }">{{ money(row.grossAmount) }}</template>
        </el-table-column>
        <el-table-column label="平台费" width="130">
          <template #default="{ row }">{{ money(row.platformFee) }}</template>
        </el-table-column>
        <el-table-column label="师傅收入" width="130">
          <template #default="{ row }">{{ money(row.technicianIncome) }}</template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="120" />
      </el-table>
    </el-card>

    <el-row :gutter="16">
      <el-col :span="14">
        <el-card>
          <template #header>对账明细 Lines</template>
          <el-table :data="lines" stripe>
            <el-table-column prop="orderNo" label="订单号" min-width="190" />
            <el-table-column prop="technicianId" label="师傅ID" width="90" />
            <el-table-column label="流水" width="120">
              <template #default="{ row }">{{ money(row.grossAmount) }}</template>
            </el-table-column>
            <el-table-column label="平台费" width="120">
              <template #default="{ row }">{{ money(row.platformFee) }}</template>
            </el-table-column>
            <el-table-column label="师傅收入" width="120">
              <template #default="{ row }">{{ money(row.technicianIncome) }}</template>
            </el-table-column>
          </el-table>
          <el-empty v-if="lines.length === 0" description="先生成一张对账单" />
        </el-card>
      </el-col>
      <el-col :span="10">
        <el-card>
          <div ref="chartRef" class="chart" />
          <el-empty v-if="incomes.length === 0" description="暂无收入数据" />
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<style scoped>
.grid { display: grid; gap: 16px; }
.chart { height: 360px; }
</style>

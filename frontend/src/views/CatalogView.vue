<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import type { Consumable, RegionPrice, ServiceCategory, ServiceItem } from '../api/types'
import { REGION_LABELS, money } from '../api/types'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const categories = ref<ServiceCategory[]>([])
const services = ref<ServiceItem[]>([])
const regionPrices = ref<RegionPrice[]>([])
const consumables = ref<Consumable[]>([])
const loading = ref(false)

const priceForm = reactive({ serviceItemId: undefined as number | undefined, regionCode: 'BEILIN', price: 0 })
const serviceForm = reactive({
  categoryId: undefined as number | undefined,
  name: '',
  skillCode: 'CLEANING',
  basePrice: 100,
  durationMinutes: 60,
})

const categoryName = computed(() => {
  const map = new Map(categories.value.map((c) => [c.id, c.name]))
  return (id: number) => map.get(id) ?? `#${id}`
})
const serviceName = computed(() => {
  const map = new Map(services.value.map((s) => [s.id, s.name]))
  return (id: number) => map.get(id) ?? `#${id}`
})

async function load() {
  loading.value = true
  try {
    ;[categories.value, services.value, regionPrices.value, consumables.value] = await Promise.all([
      api.get<ServiceCategory[]>('/catalog/categories'),
      api.get<ServiceItem[]>('/catalog/services'),
      api.get<RegionPrice[]>('/catalog/region-prices'),
      api.get<Consumable[]>('/catalog/consumables'),
    ])
    priceForm.serviceItemId = services.value[0]?.id
    serviceForm.categoryId = categories.value[0]?.id
  } finally {
    loading.value = false
  }
}

async function saveRegionPrice() {
  await api.put('/catalog/region-prices', priceForm)
  ElMessage.success('区域价已保存（只影响新订单，历史订单用价格快照）')
  await load()
}

async function createService() {
  await api.post('/catalog/services', serviceForm)
  ElMessage.success('服务已创建')
  await load()
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="grid">
    <el-card>
      <template #header>服务项目 Services</template>
      <el-table :data="services" stripe>
        <el-table-column label="类目" width="140">
          <template #default="{ row }">{{ categoryName(row.categoryId) }}</template>
        </el-table-column>
        <el-table-column prop="name" label="服务" min-width="190" />
        <el-table-column prop="skillCode" label="技能" width="120" />
        <el-table-column label="基础价" width="110">
          <template #default="{ row }">{{ money(row.basePrice) }}</template>
        </el-table-column>
        <el-table-column prop="durationMinutes" label="时长(分钟)" width="110" />
        <el-table-column prop="status" label="状态" width="100" />
      </el-table>

      <template v-if="auth.role === 'MERCHANT_ADMIN'">
        <el-divider>新增服务</el-divider>
        <el-form :model="serviceForm" inline>
          <el-form-item label="类目">
            <el-select v-model="serviceForm.categoryId" style="width: 160px">
              <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="名称"><el-input v-model="serviceForm.name" style="width: 180px" /></el-form-item>
          <el-form-item label="技能"><el-input v-model="serviceForm.skillCode" style="width: 130px" /></el-form-item>
          <el-form-item label="基础价"><el-input-number v-model="serviceForm.basePrice" :min="0" /></el-form-item>
          <el-form-item label="时长"><el-input-number v-model="serviceForm.durationMinutes" :min="15" :step="15" /></el-form-item>
          <el-button type="primary" @click="createService">创建</el-button>
        </el-form>
      </template>
    </el-card>

    <el-card>
      <template #header>区域定价 Region Pricing（优先于基础价）</template>
      <el-table :data="regionPrices" stripe>
        <el-table-column label="服务" min-width="190">
          <template #default="{ row }">{{ serviceName(row.serviceItemId) }}</template>
        </el-table-column>
        <el-table-column label="区域" width="160">
          <template #default="{ row }">{{ REGION_LABELS[row.regionCode] || row.regionCode }}</template>
        </el-table-column>
        <el-table-column label="价格" width="120">
          <template #default="{ row }">{{ money(row.price) }}</template>
        </el-table-column>
      </el-table>

      <template v-if="auth.role === 'MERCHANT_ADMIN'">
        <el-divider>设置区域价</el-divider>
        <el-form :model="priceForm" inline>
          <el-form-item label="服务">
            <el-select v-model="priceForm.serviceItemId" style="width: 220px">
              <el-option v-for="s in services" :key="s.id" :label="s.name" :value="s.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="区域">
            <el-select v-model="priceForm.regionCode" style="width: 160px">
              <el-option v-for="(label, value) in REGION_LABELS" :key="value" :label="label" :value="value" />
            </el-select>
          </el-form-item>
          <el-form-item label="价格"><el-input-number v-model="priceForm.price" :min="0" /></el-form-item>
          <el-button type="primary" @click="saveRegionPrice">保存</el-button>
        </el-form>
      </template>
    </el-card>

    <el-card>
      <template #header>耗材库存 Consumables（开始服务时扣减，取消/异常回滚）</template>
      <el-table :data="consumables" stripe>
        <el-table-column prop="name" label="耗材" min-width="220" />
        <el-table-column prop="unit" label="单位" width="110" />
        <el-table-column prop="stockQty" label="库存" width="110" />
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
.grid { display: grid; gap: 16px; }
</style>

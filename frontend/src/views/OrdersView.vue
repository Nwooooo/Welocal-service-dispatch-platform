<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import type { Customer, ServiceItem, ServiceOrder } from '../api/types'
import { REGION_LABELS, STATUS_LABELS, formatTime, money } from '../api/types'
import { useAuthStore } from '../stores/auth'
import OrderDetailDrawer from './OrderDetailDrawer.vue'

const auth = useAuthStore()
const orders = ref<ServiceOrder[]>([])
const services = ref<ServiceItem[]>([])
const customers = ref<Customer[]>([])
const statusFilter = ref('')
const loading = ref(false)
const selected = ref<ServiceOrder | null>(null)
const drawerOpen = ref(false)
const createOpen = ref(false)

const form = reactive({
  customerId: undefined as number | undefined,
  serviceItemId: undefined as number | undefined,
  regionCode: 'BEILIN',
  address: 'Demo address, BEILIN district (fictional)',
  scheduledStart: '',
  urgent: false,
  couponCode: '',
  remark: '',
})

async function load() {
  loading.value = true
  try {
    orders.value = await api.get<ServiceOrder[]>('/orders', {
      status: statusFilter.value || undefined,
    })
    if (selected.value) {
      selected.value = orders.value.find((o) => o.id === selected.value!.id) ?? selected.value
    }
  } finally {
    loading.value = false
  }
}

async function openCreate() {
  services.value = await api.get<ServiceItem[]>('/catalog/services')
  if (auth.canDispatch) {
    customers.value = await api.get<Customer[]>('/catalog/customers')
    form.customerId = customers.value[0]?.id
  }
  form.serviceItemId = services.value[0]?.id
  const tomorrow = new Date(Date.now() + 24 * 3600 * 1000)
  tomorrow.setMinutes(0, 0, 0)
  form.scheduledStart = tomorrow.toISOString().slice(0, 19)
  createOpen.value = true
}

async function create() {
  // One idempotency key per form opening: double-clicks / retries replay safely.
  const key = `web-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`
  await api.post('/orders', { ...form, couponCode: form.couponCode || null }, { 'Idempotency-Key': key })
  ElMessage.success('订单已创建，价格快照已冻结')
  createOpen.value = false
  await load()
}

function open(order: ServiceOrder) {
  selected.value = order
  drawerOpen.value = true
}

onMounted(load)
</script>

<template>
  <el-card>
    <div class="toolbar">
      <el-select v-model="statusFilter" placeholder="全部状态" clearable style="width: 200px" @change="load">
        <el-option v-for="(label, value) in STATUS_LABELS" :key="value" :label="`${label} ${value}`" :value="value" />
      </el-select>
      <el-button @click="load">刷新</el-button>
      <el-button v-if="auth.role !== 'TECHNICIAN'" type="primary" @click="openCreate">新建订单</el-button>
    </div>

    <el-table v-loading="loading" :data="orders" stripe @row-click="open">
      <el-table-column prop="orderNo" label="订单号" width="190" />
      <el-table-column prop="serviceName" label="服务" min-width="170" />
      <el-table-column label="区域" width="130">
        <template #default="{ row }">{{ REGION_LABELS[row.regionCode] || row.regionCode }}</template>
      </el-table-column>
      <el-table-column label="预约时间" width="160">
        <template #default="{ row }">{{ formatTime(row.scheduledStart) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="150">
        <template #default="{ row }">
          <el-tag>{{ STATUS_LABELS[row.status as keyof typeof STATUS_LABELS] }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="technicianId" label="师傅ID" width="90" />
      <el-table-column label="总价" width="110">
        <template #default="{ row }">{{ money(row.totalAmount) }}</template>
      </el-table-column>
      <el-table-column label="加急" width="70">
        <template #default="{ row }">
          <el-tag v-if="row.urgent" type="danger" size="small">加急</el-tag>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="createOpen" title="新建订单 Create Order" width="560px">
      <el-form :model="form" label-width="96px">
        <el-form-item v-if="auth.canDispatch" label="客户">
          <el-select v-model="form.customerId" style="width: 100%">
            <el-option v-for="c in customers" :key="c.id" :label="`${c.displayName} (${c.username})`" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="服务">
          <el-select v-model="form.serviceItemId" style="width: 100%">
            <el-option
              v-for="s in services"
              :key="s.id"
              :label="`${s.name} · 基础价 ${money(s.basePrice)} · ${s.durationMinutes}分钟`"
              :value="s.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="区域">
          <el-select v-model="form.regionCode" style="width: 100%">
            <el-option v-for="(label, value) in REGION_LABELS" :key="value" :label="label" :value="value" />
          </el-select>
        </el-form-item>
        <el-form-item label="地址">
          <el-input v-model="form.address" />
        </el-form-item>
        <el-form-item label="预约时间">
          <el-date-picker
            v-model="form.scheduledStart"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="加急">
          <el-switch v-model="form.urgent" />
          <span class="muted">加急费 +30%，下单时写入价格快照</span>
        </el-form-item>
        <el-form-item label="优惠券">
          <el-input v-model="form.couponCode" placeholder="如 WELCOME20（满100减20）" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createOpen = false">取消</el-button>
        <el-button type="primary" @click="create">创建订单</el-button>
      </template>
    </el-dialog>

    <OrderDetailDrawer v-model="drawerOpen" :order="selected" @changed="load" />
  </el-card>
</template>

<style scoped>
.toolbar { display: flex; gap: 10px; margin-bottom: 14px; }
.muted { color: #909399; font-size: 12px; margin-left: 10px; }
</style>

export type Role =
  | 'PLATFORM_ADMIN'
  | 'MERCHANT_ADMIN'
  | 'DISPATCHER'
  | 'TECHNICIAN'
  | 'CUSTOMER'

export interface LoginResult {
  token: string
  userId: number
  tenantId: number
  username: string
  displayName: string
  role: Role
}

export type OrderStatus =
  | 'PENDING_DISPATCH'
  | 'ASSIGNED'
  | 'ACCEPTED'
  | 'EN_ROUTE'
  | 'ARRIVED'
  | 'IN_SERVICE'
  | 'COMPLETED'
  | 'CONFIRMED'
  | 'EXCEPTION'
  | 'CANCELLED'

export interface ServiceOrder {
  id: number
  tenantId: number
  orderNo: string
  customerId: number
  serviceItemId: number
  serviceName: string
  regionCode: string
  address: string
  scheduledStart: string
  scheduledEnd: string
  urgent: boolean
  status: OrderStatus
  technicianId: number | null
  unitPrice: number
  urgentFee: number
  discountAmount: number
  totalAmount: number
  pricingDetail: string
  couponCode: string | null
  remark: string | null
  rating: number | null
  ratingComment: string | null
  version: number
  createdAt: string
}

export interface OrderStatusLog {
  id: number
  orderId: number
  fromStatus: string | null
  toStatus: string
  operatorId: number
  operatorRole: string
  reason: string | null
  createdAt: string
}

export interface ServiceCategory {
  id: number
  tenantId: number
  name: string
  sortNo: number
}

export interface ServiceItem {
  id: number
  tenantId: number
  categoryId: number
  name: string
  skillCode: string
  basePrice: number
  durationMinutes: number
  status: string
}

export interface RegionPrice {
  id: number
  tenantId: number
  serviceItemId: number
  regionCode: string
  price: number
}

export interface TechnicianView {
  id: number
  userId: number
  displayName: string
  regionCode: string
  rating: number
  status: string
  skills: string[]
}

export interface Customer {
  id: number
  tenantId: number
  username: string
  displayName: string
  role: Role
}

export interface Consumable {
  id: number
  tenantId: number
  name: string
  unit: string
  stockQty: number
}

export interface SettlementStatement {
  id: number
  tenantId: number
  periodStart: string
  periodEnd: string
  orderCount: number
  grossAmount: number
  platformFee: number
  technicianIncome: number
  status: string
  createdAt: string
}

export interface SettlementLine {
  id: number
  statementId: number
  orderId: number
  orderNo: string
  technicianId: number | null
  grossAmount: number
  platformFee: number
  technicianIncome: number
}

export interface TechnicianIncome {
  technicianId: number
  income: number
  orderCount: number
}

export interface NotificationItem {
  id: number
  title: string
  content: string
  bizType: string | null
  bizId: number | null
  readFlag: boolean
  createdAt: string
}

export const STATUS_LABELS: Record<OrderStatus, string> = {
  PENDING_DISPATCH: '待派单',
  ASSIGNED: '已派单',
  ACCEPTED: '已接单',
  EN_ROUTE: '出发中',
  ARRIVED: '已到达',
  IN_SERVICE: '服务中',
  COMPLETED: '待确认',
  CONFIRMED: '已完成',
  EXCEPTION: '异常',
  CANCELLED: '已取消',
}

export const REGION_LABELS: Record<string, string> = {
  BEILIN: '碑林区 BEILIN',
  YANTA: '雁塔区 YANTA',
  WEIYANG: '未央区 WEIYANG',
}

export function formatTime(value: string | null): string {
  if (!value) return '-'
  return value.replace('T', ' ').slice(0, 16)
}

export function money(value: number | null | undefined): string {
  return `¥${Number(value ?? 0).toFixed(2)}`
}

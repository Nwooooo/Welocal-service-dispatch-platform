/**
 * API types mirroring the backend contract (verified against
 * backend controllers/domain and frontend/src/api/types.ts).
 * Every response is wrapped in ApiResponse<T> = { code, message, data },
 * code === 0 means success.
 */

export interface ApiResponse<T> {
  code: number
  message: string
  data: T
}

/** backend domain/Role.java */
export type Role =
  | 'PLATFORM_ADMIN'
  | 'MERCHANT_ADMIN'
  | 'DISPATCHER'
  | 'TECHNICIAN'
  | 'CUSTOMER'

/** POST /api/auth/login response (AuthService.LoginResult). role is the enum name. */
export interface LoginResult {
  token: string
  /** Present in newer backend builds; this client does not use refresh yet
   *  (401 sends the user back to login). */
  refreshToken?: string
  userId: number
  tenantId: number
  username: string
  displayName: string
  role: Role
}

/** GET /api/auth/me response (no displayName — login result is richer). */
export interface MeResult {
  userId: number
  tenantId: number
  username: string
  role: Role
}

/** backend domain/OrderStatus.java */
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

/** Technician fulfilment actions accepted by POST /api/orders/{id}/actions. */
export type TechnicianAction =
  | 'ACCEPT'
  | 'DEPART'
  | 'ARRIVE'
  | 'START'
  | 'COMPLETE'
  | 'EXCEPTION'

export interface ServiceOrder {
  id: number
  tenantId: number
  orderNo: string
  customerId: number
  serviceItemId: number
  serviceName: string
  regionCode: string
  address: string
  /** LocalDateTime serialized as e.g. "2026-12-31T10:00:00" */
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
  /** e.g. "ON_SALE" — only ON_SALE items can be ordered (backend enforces). */
  status: string
}

export interface RegionPrice {
  id: number
  tenantId: number
  serviceItemId: number
  regionCode: string
  price: number
}

/** GET /api/orders/{id}/consumables — planned/deducted consumable lines. */
export interface OrderConsumable {
  id: number
  tenantId: number
  orderId: number
  consumableId: number
  qty: number
  /** PLANNED | DEDUCTED | RESTORED */
  status: string
}

export interface NotificationItem {
  id: number
  tenantId: number
  userId: number
  title: string
  content: string
  bizType: string | null
  bizId: number | null
  readFlag: boolean
  createdAt: string
}

/** GET /api/notifications response data. */
export interface NotificationList {
  items: NotificationItem[]
  unread: number
}

/**
 * POST /api/orders body (OrderController.CreateOrderRequest).
 * tenantId/customerId are optional: for CUSTOMER the backend derives both
 * from the JWT, so the customer client omits them.
 * scheduledStart is a LocalDateTime string "yyyy-MM-ddTHH:mm:ss".
 */
export interface CreateOrderRequest {
  tenantId?: number
  customerId?: number
  serviceItemId: number
  regionCode: string
  address: string
  scheduledStart: string
  urgent: boolean
  couponCode?: string | null
  remark?: string | null
}

import { http } from './client'
import type {
  CreateOrderRequest,
  LoginResult,
  MeResult,
  NotificationList,
  OrderConsumable,
  OrderStatus,
  OrderStatusLog,
  RegionPrice,
  ServiceCategory,
  ServiceItem,
  ServiceOrder,
  TechnicianAction,
} from './types'

export * from './types'
export { ApiError } from './client'

export const authApi = {
  /** POST /api/auth/login — returns JWT + profile. */
  login: (username: string, password: string) =>
    http.post<LoginResult>('/api/auth/login', { username, password }),
  /** GET /api/auth/me — current JWT identity. */
  me: () => http.get<MeResult>('/api/auth/me'),
}

export const catalogApi = {
  categories: () => http.get<ServiceCategory[]>('/api/catalog/categories'),
  services: () => http.get<ServiceItem[]>('/api/catalog/services'),
  regionPrices: () => http.get<RegionPrice[]>('/api/catalog/region-prices'),
}

export const orderApi = {
  /**
   * POST /api/orders. The Idempotency-Key makes double-taps / retries safe:
   * replaying the same key returns the original order (backend guarantee).
   */
  create: (body: CreateOrderRequest, idempotencyKey: string) =>
    http.post<ServiceOrder>('/api/orders', body as unknown as Record<string, unknown>, {
      'Idempotency-Key': idempotencyKey,
    }),

  /**
   * GET /api/orders[?status=]. Visibility is scoped server-side by role:
   * CUSTOMER sees own orders, TECHNICIAN sees orders assigned to them.
   */
  list: (status?: OrderStatus) =>
    http.get<ServiceOrder[]>(`/api/orders${status ? `?status=${status}` : ''}`),

  detail: (id: number) => http.get<ServiceOrder>(`/api/orders/${id}`),

  timeline: (id: number) => http.get<OrderStatusLog[]>(`/api/orders/${id}/timeline`),

  consumables: (id: number) => http.get<OrderConsumable[]>(`/api/orders/${id}/consumables`),

  /** POST /api/orders/{id}/actions — TECHNICIAN only. */
  technicianAction: (id: number, action: TechnicianAction, reason?: string) =>
    http.post<ServiceOrder>(`/api/orders/${id}/actions`, { action, reason: reason ?? null }),

  /** POST /api/orders/{id}/cancel — CUSTOMER (and dispatch roles). */
  cancel: (id: number, reason?: string) =>
    http.post<ServiceOrder>(`/api/orders/${id}/cancel`, { reason: reason ?? null }),

  /** POST /api/orders/{id}/reschedule — only PENDING_DISPATCH/ASSIGNED/ACCEPTED. */
  reschedule: (id: number, scheduledStart: string) =>
    http.post<ServiceOrder>(`/api/orders/${id}/reschedule`, { scheduledStart }),

  /** POST /api/orders/{id}/confirm — CUSTOMER, only from COMPLETED; rating 1-5. */
  confirm: (id: number, rating?: number, comment?: string) =>
    http.post<ServiceOrder>(`/api/orders/${id}/confirm`, {
      rating: rating ?? null,
      comment: comment ?? null,
    }),
}

export const notificationApi = {
  /** GET /api/notifications — latest 50 for the current user + unread count. */
  list: () => http.get<NotificationList>('/api/notifications'),
  /** POST /api/notifications/read-all */
  readAll: () => http.post<{ done: boolean }>('/api/notifications/read-all'),
}

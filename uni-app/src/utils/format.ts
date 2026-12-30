import type { OrderStatus, TechnicianAction } from '../api/types'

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

export function statusLabel(status: string): string {
  return STATUS_LABELS[status as OrderStatus] ?? status
}

/** Regions seeded in DemoDataInitializer / used by region prices. */
export const REGIONS = [
  { code: 'BEILIN', label: '碑林区' },
  { code: 'YANTA', label: '雁塔区' },
  { code: 'WEIYANG', label: '未央区' },
] as const

export function regionLabel(code: string): string {
  const found = REGIONS.find((r) => r.code === code)
  return found ? `${found.label} ${code}` : code
}

export function formatTime(value: string | null | undefined): string {
  if (!value) return '-'
  return value.replace('T', ' ').slice(0, 16)
}

export function money(value: number | null | undefined): string {
  return `¥${Number(value ?? 0).toFixed(2)}`
}

/**
 * Technician actions per status — mirrors OrderStateMachine transitions
 * (and frontend OrderDetailDrawer): ACCEPT from ASSIGNED, then
 * DEPART/ARRIVE/START/COMPLETE in order; EXCEPTION is allowed from
 * ACCEPTED through IN_SERVICE. ASSIGNED has no EXCEPTION transition.
 */
export const TECHNICIAN_ACTIONS: Partial<
  Record<OrderStatus, { action: TechnicianAction; label: string; danger?: boolean }[]>
> = {
  ASSIGNED: [{ action: 'ACCEPT', label: '接单' }],
  ACCEPTED: [
    { action: 'DEPART', label: '出发' },
    { action: 'EXCEPTION', label: '异常上报', danger: true },
  ],
  EN_ROUTE: [
    { action: 'ARRIVE', label: '到达' },
    { action: 'EXCEPTION', label: '异常上报', danger: true },
  ],
  ARRIVED: [
    { action: 'START', label: '开始服务' },
    { action: 'EXCEPTION', label: '异常上报', danger: true },
  ],
  IN_SERVICE: [
    { action: 'COMPLETE', label: '完成服务' },
    { action: 'EXCEPTION', label: '异常上报', danger: true },
  ],
}

/** Customer cancel is legal from these statuses (OrderStateMachine). */
export const CANCELLABLE: OrderStatus[] = [
  'PENDING_DISPATCH',
  'ASSIGNED',
  'ACCEPTED',
  'EN_ROUTE',
  'ARRIVED',
  'EXCEPTION',
]

/** Customer reschedule is legal only before departure (OrderService). */
export const RESCHEDULABLE: OrderStatus[] = ['PENDING_DISPATCH', 'ASSIGNED', 'ACCEPTED']

export function toastError(err: unknown) {
  const message = err instanceof Error ? err.message : String(err)
  uni.showToast({ title: message, icon: 'none', duration: 3000 })
}

export function pad2(n: number): string {
  return String(n).padStart(2, '0')
}

/** "yyyy-MM-dd" for a Date in local time (picker value format). */
export function datePart(d: Date): string {
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`
}

/** "HH:mm" for a Date in local time (picker value format). */
export function timePart(d: Date): string {
  return `${pad2(d.getHours())}:${pad2(d.getMinutes())}`
}

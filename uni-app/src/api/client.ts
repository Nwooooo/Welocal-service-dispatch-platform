import { API_BASE_URL } from '../config'
import type { ApiResponse } from './types'

/** Same storage keys as the web admin (frontend/src/api/client.ts). */
export const TOKEN_KEY = 'dispatch-token'
export const USER_KEY = 'dispatch-user'

export class ApiError extends Error {
  statusCode: number
  constructor(message: string, statusCode: number) {
    super(message)
    this.name = 'ApiError'
    this.statusCode = statusCode
  }
}

let redirectingToLogin = false

function handleUnauthorized() {
  uni.removeStorageSync(TOKEN_KEY)
  uni.removeStorageSync(USER_KEY)
  if (redirectingToLogin) return
  const pages = getCurrentPages()
  const current = pages[pages.length - 1]?.route
  if (current === 'pages/login/login') return
  redirectingToLogin = true
  uni.reLaunch({
    url: '/pages/login/login',
    complete: () => {
      redirectingToLogin = false
    },
  })
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE'
  data?: Record<string, unknown>
  header?: Record<string, string>
}

/**
 * uni.request wrapper: attaches the JWT as `Authorization: Bearer <token>`,
 * unwraps ApiResponse<T> (code !== 0 throws), and on HTTP 401 clears the
 * session and relaunches to the login page. Network failures (backend not
 * running, wrong base URL) reject with a readable message.
 */
export function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const token = uni.getStorageSync(TOKEN_KEY) as string | ''
  const header: Record<string, string> = {
    'Content-Type': 'application/json',
    ...(options.header ?? {}),
  }
  if (token) header.Authorization = `Bearer ${token}`

  return new Promise<T>((resolve, reject) => {
    uni.request({
      url: `${API_BASE_URL}${path}`,
      method: options.method ?? 'GET',
      data: options.data,
      header,
      timeout: 15000,
      success: (res) => {
        const body = res.data as ApiResponse<T> | undefined
        if (res.statusCode === 401) {
          handleUnauthorized()
          reject(new ApiError(body?.message || '登录已过期，请重新登录', 401))
          return
        }
        if (res.statusCode < 200 || res.statusCode >= 300) {
          reject(
            new ApiError(body?.message || `请求失败（HTTP ${res.statusCode}）`, res.statusCode),
          )
          return
        }
        if (!body || typeof body.code !== 'number') {
          reject(new ApiError('响应格式异常', res.statusCode))
          return
        }
        if (body.code !== 0) {
          reject(new ApiError(body.message || '请求失败', res.statusCode))
          return
        }
        resolve(body.data)
      },
      fail: (err) => {
        reject(
          new ApiError(
            `无法连接后端 ${API_BASE_URL}（${err.errMsg || 'network error'}），请确认后端已启动`,
            0,
          ),
        )
      },
    })
  })
}

export const http = {
  get: <T>(path: string) => request<T>(path),
  post: <T>(path: string, data?: Record<string, unknown>, header?: Record<string, string>) =>
    request<T>(path, { method: 'POST', data, header }),
  put: <T>(path: string, data?: Record<string, unknown>) =>
    request<T>(path, { method: 'PUT', data }),
}

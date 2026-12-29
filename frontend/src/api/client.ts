import axios, { AxiosError } from 'axios'
import { ElMessage } from 'element-plus'

export interface ApiResponse<T> {
  code: number
  message: string
  data: T
}

const http = axios.create({ baseURL: '/api', timeout: 15000 })

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('dispatch-token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

http.interceptors.response.use(
  (response) => response,
  (error: AxiosError<ApiResponse<unknown>>) => {
    const message = error.response?.data?.message || error.message
    if (error.response?.status === 401) {
      localStorage.removeItem('dispatch-token')
      localStorage.removeItem('dispatch-user')
      if (location.pathname !== '/login') location.href = '/login'
    } else {
      ElMessage.error(message)
    }
    return Promise.reject(error)
  },
)

async function unwrap<T>(promise: Promise<{ data: ApiResponse<T> }>): Promise<T> {
  const { data } = await promise
  if (data.code !== 0) throw new Error(data.message)
  return data.data
}

export const api = {
  get: <T>(url: string, params?: Record<string, unknown>) =>
    unwrap<T>(http.get(url, { params })),
  post: <T>(url: string, body?: unknown, headers?: Record<string, string>) =>
    unwrap<T>(http.post(url, body, { headers })),
  put: <T>(url: string, body?: unknown) => unwrap<T>(http.put(url, body)),
  download: async (url: string, filename: string) => {
    const response = await http.get(url, { responseType: 'blob' })
    const link = document.createElement('a')
    link.href = URL.createObjectURL(response.data as Blob)
    link.download = filename
    link.click()
    URL.revokeObjectURL(link.href)
  },
}

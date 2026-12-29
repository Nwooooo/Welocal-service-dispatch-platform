import { defineStore } from 'pinia'
import { api } from '../api/client'
import type { LoginResult } from '../api/types'

interface AuthState {
  user: LoginResult | null
}

export const useAuthStore = defineStore('auth', {
  state: (): AuthState => ({
    user: JSON.parse(localStorage.getItem('dispatch-user') || 'null') as LoginResult | null,
  }),
  getters: {
    isLoggedIn: (state) => !!state.user,
    role: (state) => state.user?.role,
    canDispatch: (state) =>
      ['DISPATCHER', 'MERCHANT_ADMIN', 'PLATFORM_ADMIN'].includes(state.user?.role ?? ''),
    canSettle: (state) =>
      ['MERCHANT_ADMIN', 'PLATFORM_ADMIN', 'DISPATCHER'].includes(state.user?.role ?? ''),
  },
  actions: {
    async login(username: string, password: string) {
      const result = await api.post<LoginResult>('/auth/login', { username, password })
      this.user = result
      localStorage.setItem('dispatch-token', result.token)
      localStorage.setItem('dispatch-user', JSON.stringify(result))
      return result
    },
    logout() {
      this.user = null
      localStorage.removeItem('dispatch-token')
      localStorage.removeItem('dispatch-user')
    },
  },
})

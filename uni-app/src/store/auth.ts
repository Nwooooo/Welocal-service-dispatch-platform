import { reactive } from 'vue'
import { authApi } from '../api'
import { TOKEN_KEY, USER_KEY } from '../api/client'
import type { LoginResult, Role } from '../api/types'

/**
 * Minimal auth store (no Pinia — one reactive object persisted to uni
 * storage). Token/user keys match the web admin so the two clients share
 * the same session shape.
 */

function loadUser(): LoginResult | null {
  try {
    const raw = uni.getStorageSync(USER_KEY) as string | ''
    return raw ? (JSON.parse(raw) as LoginResult) : null
  } catch {
    return null
  }
}

export const authState = reactive<{ user: LoginResult | null }>({
  user: loadUser(),
})

export const isLoggedIn = () => !!authState.user && !!uni.getStorageSync(TOKEN_KEY)
export const currentRole = (): Role | undefined => authState.user?.role
export const isCustomer = () => currentRole() === 'CUSTOMER'
export const isTechnician = () => currentRole() === 'TECHNICIAN'

export async function login(username: string, password: string): Promise<LoginResult> {
  const result = await authApi.login(username, password)
  authState.user = result
  uni.setStorageSync(TOKEN_KEY, result.token)
  uni.setStorageSync(USER_KEY, JSON.stringify(result))
  return result
}

export function logout() {
  authState.user = null
  uni.removeStorageSync(TOKEN_KEY)
  uni.removeStorageSync(USER_KEY)
}

/**
 * Landing page per role. This client only serves CUSTOMER and TECHNICIAN;
 * dispatch/admin roles belong in the web admin (frontend/), so they get
 * null here and the caller explains instead of pretending to support them.
 */
export function homePageForRole(role: Role | undefined): string | null {
  if (role === 'CUSTOMER') return '/pages/customer/services'
  if (role === 'TECHNICIAN') return '/pages/technician/orders'
  return null
}

/** Route guard for role pages: returns true when the page may render. */
export function guardRole(role: Role): boolean {
  if (!isLoggedIn()) {
    uni.reLaunch({ url: '/pages/login/login' })
    return false
  }
  if (currentRole() !== role) {
    const home = homePageForRole(currentRole())
    uni.reLaunch({ url: home ?? '/pages/login/login' })
    return false
  }
  return true
}

import { create } from 'zustand'
import { User } from '../types'

export interface BrowserSession {
  user: User
  expiresAt: number
  csrfToken: string
}

interface AuthState {
  expiresAt: number | null
  csrfToken: string | null
  user: User | null
  isAuthenticated: boolean
  initialized: boolean
  setAuth: (session: BrowserSession) => void
  restore: () => Promise<void>
  clearSession: () => void
  logout: () => Promise<void>
}

const apiBase = import.meta.env.VITE_API_URL || ''
localStorage.removeItem('auth-storage')

export const useAuthStore = create<AuthState>()((set, get) => ({
  user: null,
  expiresAt: null,
  csrfToken: null,
  isAuthenticated: false,
  initialized: false,
  setAuth: (session) => set({ ...session, isAuthenticated: true, initialized: true }),
  restore: async () => {
    try {
      const response = await fetch(`${apiBase}/api/auth/session`, { credentials: 'include', cache: 'no-store' })
      if (response.ok) get().setAuth(await response.json() as BrowserSession)
    } catch {
      // Keep login available when the backend is temporarily unreachable.
    } finally {
      set({ initialized: true })
    }
  },
  clearSession: () => set({ user: null, expiresAt: null, csrfToken: null, isAuthenticated: false }),
  logout: async () => {
    const csrfToken = get().csrfToken
    const response = await fetch(`${apiBase}/api/auth/session/logout`, {
      method: 'POST', credentials: 'include',
      headers: { 'X-Attendra-Client': 'web', 'X-CSRF-Token': csrfToken || '' },
    })
    if (!response.ok && response.status !== 401) throw new Error('Sessiyadan çıxış təsdiqlənmədi. Yenidən cəhd edin.')
    get().clearSession()
  },
}))

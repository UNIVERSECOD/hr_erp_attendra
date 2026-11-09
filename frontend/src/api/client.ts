import axios, { type InternalAxiosRequestConfig } from 'axios'
import { useAuthStore } from '../store/authStore'

const API_URL = import.meta.env.VITE_API_URL || ''
type SessionRequest = InternalAxiosRequestConfig & { sessionUserId?: number; sessionRetried?: boolean }
let sessionRefresh: Promise<void> | null = null

const client = axios.create({
  withCredentials: true,
  baseURL: `${API_URL}/api`,
  headers: {
    'Content-Type': 'application/json',
  },
})

client.interceptors.request.use((config) => {
  if (config.data instanceof FormData) {
    config.headers = config.headers ?? {}
    delete config.headers['Content-Type']
  }

  config.headers['X-Attendra-Client'] = 'web'
  const request = config as SessionRequest
  if (!request.sessionRetried) request.sessionUserId = useAuthStore.getState().user?.id
  const csrfToken = useAuthStore.getState().csrfToken
  if (csrfToken) config.headers['X-CSRF-Token'] = csrfToken
  return config
})

client.interceptors.response.use(
  (response) => response,
  async (error) => {
    const status = error.response?.status
    const request = error.config as SessionRequest | undefined
    // This code is emitted before the backend executes the operation; replay it at most once.
    if (status === 403 && error.response?.data?.code === 'SESSION_CSRF_INVALID' && request && !request.sessionRetried) {
      request.sessionRetried = true
      if (!sessionRefresh) sessionRefresh = useAuthStore.getState().restore().finally(() => { sessionRefresh = null })
      await sessionRefresh
      if (!request.sessionUserId || useAuthStore.getState().user?.id !== request.sessionUserId) {
        window.location.href = '/'
        return Promise.reject(error)
      }
      return client.request(request)
    }
    const url = String(error.config?.url || '')
    const isAuthEndpoint =
      url.includes('/auth/session/') ||
      url.includes('/auth/login') ||
      url.includes('/auth/signup') ||
      url.includes('/auth/initial-setup') ||
      url.includes('/auth/refresh')

    // Do not bounce login/signup pages to /login on credential errors.
    if (status === 401 && !isAuthEndpoint) {
      useAuthStore.getState().clearSession()
      window.location.href = '/login'
    }
    return Promise.reject(error)
  }
)

export default client

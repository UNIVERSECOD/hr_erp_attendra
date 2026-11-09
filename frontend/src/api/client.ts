import axios from 'axios'
import { useAuthStore } from '../store/authStore'

const API_URL = import.meta.env.VITE_API_URL || ''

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
  const csrfToken = useAuthStore.getState().csrfToken
  if (csrfToken) config.headers['X-CSRF-Token'] = csrfToken
  return config
})

client.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status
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

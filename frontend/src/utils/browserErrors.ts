import client from '../api/client'
import { useAuthStore } from '../store/authStore'

const screens: Record<string, string> = {
  '/employees': 'EMPLOYEES', '/devices': 'DEVICES', '/settings': 'SETTINGS',
  '/attendance': 'ATTENDANCE', '/reports': 'REPORTS',
  '/': 'DASHBOARD', '/branches': 'AREAS', '/departments': 'DEPARTMENTS', '/positions': 'POSITIONS',
  '/open-sessions': 'SESSIONS', '/transport-report': 'TRANSPORT', '/work-schedule': 'SCHEDULE',
  '/tabel': 'TIMESHEET', '/permissions': 'LEAVE', '/access-logs': 'ACCESS', '/device-log-search': 'DEVICE_SEARCH',
  '/setup/import-employees': 'IMPORT', '/audit-logs': 'AUDIT', '/errors': 'JOURNAL',
}

const errorTypes = new Set(['Error', 'TypeError', 'ReferenceError', 'RangeError', 'SyntaxError', 'URIError', 'AggregateError', 'AxiosError'])

function scriptLocation(event?: ErrorEvent) {
  if (!event?.filename?.startsWith(window.location.origin + '/assets/')) return {}
  const url = new URL(event.filename)
  const match = /^\/assets\/([A-Za-z][A-Za-z0-9_-]{0,64}-[A-Za-z0-9_-]{8}\.js)$/.exec(url.pathname)
  if (url.origin !== window.location.origin || !match) return {}
  return { asset: match[1], line: event.lineno || undefined, column: event.colno || undefined }
}

export function registerBrowserErrorReporting() {
  const recent = new Map<string, number>()
  const report = (kind: 'SCRIPT' | 'PROMISE', cause: unknown, event?: ErrorEvent) => {
    if (!useAuthStore.getState().isAuthenticated) return
    const screen = screens[window.location.pathname] || 'OTHER'
    const key = screen + kind
    const now = Date.now()
    if (now - (recent.get(key) ?? 0) < 60000) return
    recent.set(key, now)
    const type = cause instanceof Error && errorTypes.has(cause.name) ? cause.name : undefined
    void client.post('/error-log/browser', { screen, kind, type, ...scriptLocation(event) }).catch(() => {})
  }
  window.addEventListener('error', event => report('SCRIPT', event.error, event))
  window.addEventListener('unhandledrejection', event => report('PROMISE', event.reason))
}

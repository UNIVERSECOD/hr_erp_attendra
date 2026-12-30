import { FormEvent, useEffect, useState } from 'react'
import client from '../api/client'
import Layout from '../components/Layout'
import PaginationBar from '../components/PaginationBar'
import { getApiErrorMessage } from '../utils/apiError'
import { formatAttendanceDateTime } from '../utils/dateTime'

const sources = { API: 'Server', DEVICE: 'Terminal', ATTENDANCE: 'Davamiyyət', BACKUP: 'Backup', BROWSER: 'Brauzer' }
const screens: Record<string, string> = {
  EMPLOYEES: 'Əməkdaşlar', DEVICES: 'Cihazlar', SETTINGS: 'Parametrlər', ATTENDANCE: 'Davamiyyət',
  REPORTS: 'Hesabatlar', DASHBOARD: 'Əsas səhifə', AREAS: 'Ərazilər', DEPARTMENTS: 'Şöbələr',
  POSITIONS: 'Vəzifələr', SESSIONS: 'Açıq sessiyalar', TRANSPORT: 'Nəqliyyat hesabatı',
  SCHEDULE: 'İş qrafiki', TIMESHEET: 'Tabel', LEAVE: 'İcazə / Məzuniyyət', ACCESS: 'Keçid tarixçəsi',
  DEVICE_SEARCH: 'Cihaz tarixçəsi', IMPORT: 'Əməkdaş idxalı', AUDIT: 'Audit jurnalı', JOURNAL: 'Xətalar', OTHER: 'Digər səhifə',
}
interface Entry {
  id: number; occurredAt: string; source: keyof typeof sources; operation: string; message: string
  httpStatus?: number; errorCode?: string; location?: string; deviceId?: number; deviceName?: string
  employeeId?: number; actorId?: number; reference?: string
}
const emptyFilters = { source: '', id: '', start: '', end: '' }
const input = 'mt-1 w-full rounded-lg border border-gray-200 bg-white px-3 py-2 text-sm text-gray-800'

export default function ErrorJournalPage() {
  const [draft, setDraft] = useState(emptyFilters)
  const [query, setQuery] = useState({ ...emptyFilters, page: 0, size: 25 })
  const [rows, setRows] = useState<Entry[]>([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    const controller = new AbortController()
    setLoading(true)
    setError('')
    const params = Object.fromEntries(Object.entries(query).filter(([, value]) => value !== ''))
    client.get<{ data: { content: Entry[], totalElements: number } }>('/error-log', { params, signal: controller.signal })
      .then(({ data }) => {
        if (controller.signal.aborted) return
        setRows(data.data.content)
        setTotal(data.data.totalElements)
      })
      .catch(cause => {
        if (controller.signal.aborted) return
        setRows([])
        setTotal(0)
        setError(getApiErrorMessage(cause, 'Xətalar yüklənmədi.'))
      })
      .finally(() => { if (!controller.signal.aborted) setLoading(false) })
    return () => controller.abort()
  }, [query])

  const filter = (event: FormEvent) => {
    event.preventDefault()
    setQuery({ ...draft, page: 0, size: query.size })
  }

  return <Layout>
    <main className="min-h-screen bg-slate-50 p-4 sm:p-8">
      <h1 className="mb-5 text-2xl font-bold text-gray-900">Xətalar</h1>
      <form onSubmit={filter} className="mb-5 grid items-end gap-4 rounded-xl bg-white p-5 shadow-sm sm:grid-cols-2 lg:grid-cols-5">
        <label className="text-xs font-medium text-gray-600">Mənbə
          <select className={input} value={draft.source} onChange={e => setDraft({ ...draft, source: e.target.value })}>
            <option value="">Hamısı</option>{Object.entries(sources).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
          </select>
        </label>
        <label className="text-xs font-medium text-gray-600">Xəta nömrəsi
          <input className={input} type="number" min="1" step="1" value={draft.id} onChange={e => setDraft({ ...draft, id: e.target.value })} />
        </label>
        <label className="text-xs font-medium text-gray-600">Başlanğıc tarixi
          <input className={input} type="date" max={draft.end || undefined} value={draft.start} onChange={e => setDraft({ ...draft, start: e.target.value })} />
        </label>
        <label className="text-xs font-medium text-gray-600">Bitmə tarixi
          <input className={input} type="date" min={draft.start || undefined} value={draft.end} onChange={e => setDraft({ ...draft, end: e.target.value })} />
        </label>
        <button disabled={loading} className="rounded-lg bg-purple-600 px-4 py-2 text-sm font-medium text-white disabled:opacity-50">Göstər / yenilə</button>
      </form>
      {error && <p role="alert" className="mb-4 rounded-lg bg-red-50 p-3 text-sm text-red-700">{error}</p>}
      <div className="overflow-hidden rounded-xl bg-white shadow-sm">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="border-b bg-slate-50 text-xs text-gray-600"><tr>
              {['Xəta №', 'Vaxt (Bakı)', 'Mənbə', 'Əməliyyat və xəta', 'Ətraflı'].map(label => <th scope="col" key={label} className="px-4 py-3">{label}</th>)}
            </tr></thead>
            <tbody className="divide-y divide-gray-100">
              {rows.map(row => <tr key={row.id} className="align-top">
                <td className="px-4 py-3 font-mono">#{row.id}</td>
                <td className="whitespace-nowrap px-4 py-3">{formatAttendanceDateTime(row.occurredAt)}</td>
                <td className="px-4 py-3">{sources[row.source]}</td>
                <td className="min-w-56 px-4 py-3"><p className="break-words font-medium text-gray-900">{row.source === 'BROWSER' ? screens[row.operation] : row.operation}</p><p className="mt-1 text-gray-600">{row.message}</p></td>
                <td className="min-w-44 px-4 py-3 text-gray-600">
                  {row.deviceId && <p>Terminal: {row.deviceName || 'Cihaz'} #{row.deviceId}</p>}
                  {row.employeeId && <p>Əməkdaş ID: {row.employeeId}</p>}
                  {row.actorId && <p>İstifadəçi ID: {row.actorId}</p>}
                  {row.httpStatus && <p>HTTP {row.httpStatus}</p>}
                  {row.errorCode && <p className="break-all font-mono text-xs">{row.errorCode}</p>}
                  {row.location && <details className="mt-1"><summary className="cursor-pointer text-xs">Kodda yeri</summary><code className="break-all text-xs">{row.location}</code></details>}
                  {row.reference && <p className="break-all">Əməliyyat ID: {row.reference}</p>}
                </td>
              </tr>)}
              {rows.length === 0 && <tr><td colSpan={5} className="p-8 text-center text-gray-500">
                {loading ? 'Yüklənir…' : error ? 'Məlumat göstərilə bilmir.' : 'Bu seçimə uyğun xəta tapılmadı.'}
              </td></tr>}
            </tbody>
          </table>
        </div>
        <PaginationBar page={query.page} pageSize={query.size} totalItems={total} loading={loading} pageSizeOptions={[25, 50, 100]} idPrefix="error-log"
          onPageChange={page => setQuery({ ...query, page })} onPageSizeChange={size => setQuery({ ...query, page: 0, size })} />
      </div>
    </main>
  </Layout>
}

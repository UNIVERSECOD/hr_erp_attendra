import client from './client.ts'

export interface VehiclePlate {
  id: number
  plate: string
}

export interface TransportPassage {
  id: number
  plate?: string
  time: string
  direction: 'ENTRY' | 'EXIT'
  confidence?: number
  employeeName?: string
  area?: string
  camera?: string
  result: string
}

export interface AnprArchiveResult {
  entryFound: number
  exitFound: number
  eligibleDays: number
  recalculatedDays: number
  unchangedDays: number
  skipped: number
}

export interface AnprArchiveState {
  id: string
  status: 'RUNNING' | 'COMPLETE' | 'FAILED'
  result?: AnprArchiveResult
  error?: string
}

export const transportApi = {
  vehicles: (employeeId: number) =>
    client.get<{ data: VehiclePlate[] }>(`/employees/${employeeId}/vehicles`),
  addVehicle: (employeeId: number, plate: string, effectiveFrom?: string) =>
    client.post<{ data: VehiclePlate }>(`/employees/${employeeId}/vehicles`, { plate, effectiveFrom }),
  retireVehicle: (employeeId: number, vehicleId: number) =>
    client.delete(`/employees/${employeeId}/vehicles/${vehicleId}`),
  report: (params: { from: string; to: string; areaId?: number; employee?: string; plate?: string; page: number }) =>
    client.get<{ data: { rows: TransportPassage[]; hasMore: boolean } }>('/transport-report', { params }),
  applyArchive: (areaId: number, from: string, to: string) =>
    client.post<{ data: AnprArchiveState }>('/transport-report/archive', { areaId, from, to }),
  archiveStatus: (id: string, signal: AbortSignal) =>
    client.get<{ data: AnprArchiveState }>(`/transport-report/archive/${id}`, { signal }),
}

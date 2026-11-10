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

export const transportApi = {
  vehicles: (employeeId: number) =>
    client.get<{ data: VehiclePlate[] }>(`/employees/${employeeId}/vehicles`),
  addVehicle: (employeeId: number, plate: string) =>
    client.post<{ data: VehiclePlate }>(`/employees/${employeeId}/vehicles`, { plate }),
  retireVehicle: (employeeId: number, vehicleId: number) =>
    client.delete(`/employees/${employeeId}/vehicles/${vehicleId}`),
  report: (params: { from: string; to: string; areaId?: number; employee?: string; plate?: string; page: number }) =>
    client.get<{ data: { rows: TransportPassage[]; hasMore: boolean } }>('/transport-report', { params }),
}

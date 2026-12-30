import { create } from 'zustand'
import { Employee, EmployeeTerminationResult } from '../types'
import { employeeApi, EmployeeListFilters } from '../api/employeeApi.ts'

interface EmployeeState {
  employees: Employee[]
  activeCount: number
  onLeaveCount: number
  totalElements: number
  totalPages: number
  currentPage: number
  loading: boolean
  error: string | null
  filters: EmployeeListFilters
  fetchEmployees: (page?: number, size?: number, filters?: EmployeeListFilters, quiet?: boolean) => Promise<boolean>
  createEmployee: (data: Partial<Employee>) => Promise<void>
  updateEmployee: (id: number, data: Partial<Employee>) => Promise<void>
  terminateEmployee: (id: number) => Promise<EmployeeTerminationResult>
}

let employeeListRequestId = 0

export const useEmployeeStore = create<EmployeeState>((set, get) => ({
  employees: [],
  activeCount: 0,
  onLeaveCount: 0,
  totalElements: 0,
  totalPages: 0,
  currentPage: 0,
  loading: false,
  error: null,
  filters: {},
  fetchEmployees: async (page = 0, size = 20, filters = get().filters, quiet = false) => {
    if (quiet && get().loading) return false
    const requestId = ++employeeListRequestId
    if (!quiet) set({ loading: true, error: null, filters })
    try {
      const res = await employeeApi.getAll(page, size, filters)
      if (requestId !== employeeListRequestId) return false
      const data = res.data
      const lastPage = Math.max(0, data.totalPages - 1)
      if (page > lastPage) return get().fetchEmployees(lastPage, size, filters, quiet)
      set({
        employees: data.content,
        activeCount: data.activeCount,
        onLeaveCount: data.onLeaveCount,
        error: null,
        totalElements: data.totalElements,
        totalPages: data.totalPages,
        currentPage: data.currentPage,
        filters,
        loading: false,
      })
      return true
    } catch (e: unknown) {
      if (requestId !== employeeListRequestId) return false
      if (!quiet) set({ error: (e as Error).message, loading: false })
      return false
    }
  },
  createEmployee: async (data) => {
    await employeeApi.create(data)
    await get().fetchEmployees(get().currentPage)
  },
  updateEmployee: async (id, data) => {
    await employeeApi.update(id, data)
    await get().fetchEmployees(get().currentPage)
  },
  terminateEmployee: async (id) => {
    const response = await employeeApi.terminate(id)
    await get().fetchEmployees(get().currentPage)
    return response.data.data
  },
}))

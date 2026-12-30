import type { EmployeeDeviceSyncResult } from '../types'

export const MAX_FACE_IMAGE_SIZE_BYTES = 5 * 1024 * 1024

export const FACE_IMAGE_SIZE_ERROR =
  'Profil şəkli 5 MB-dan böyük ola bilməz. Daha kiçik şəkil seçin.'

export const validateFaceImageSize = (file: File): string | null =>
  file.size > MAX_FACE_IMAGE_SIZE_BYTES ? FACE_IMAGE_SIZE_ERROR : null

export function terminalEmployeeMatches(deviceNo: string | undefined, hrCode: string | undefined, candidate: unknown): boolean {
  const expected = deviceNo?.trim() || hrCode?.trim()
  return Boolean(expected && expected === String(candidate ?? '').trim())
}

export const faceSyncWarning = (result: EmployeeDeviceSyncResult): string | null => {
  if (result.totalDevices === 0) return 'Əməkdaşa terminal təyin edilməyib.'
  if (result.facesSynced === result.totalDevices && result.failedDevices === 0) return null
  return [`Şəkli qəbul edən terminallar: ${result.facesSynced}/${result.totalDevices}.`, ...result.errors].join(' ')
}

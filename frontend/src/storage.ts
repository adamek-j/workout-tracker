export const STORAGE_KEY = 'workout-tracker-v1'

type NativePort = {
  postMessage: (message: string) => void
  onmessage: ((event: { data: string }) => void) | null
}

declare global {
  interface Window {
    WorkoutNative?: NativePort
  }
}

const pending = new Map<string, {
  resolve: (value: unknown) => void
  reject: (reason: Error) => void
  timer: ReturnType<typeof setTimeout>
}>()

export function isAndroidApp(): boolean {
  return window.location.origin === 'https://appassets.androidplatform.net'
}

function nativeRequest(action: 'load' | 'save', payload?: unknown): Promise<unknown> {
  const port = window.WorkoutNative
  if (!port) return Promise.reject(new Error('Android storage is unavailable. Restart the app.'))

  port.onmessage = event => {
    try {
      const response = JSON.parse(event.data)
      const request = pending.get(response.id)
      if (!request) return
      clearTimeout(request.timer)
      pending.delete(response.id)
      if (response.ok === true) request.resolve(response.payload)
      else request.reject(new Error(response.error || 'Android storage failed.'))
    } catch {
      // Ignore malformed/unsolicited messages; outstanding requests still time out.
    }
  }

  return new Promise((resolve, reject) => {
    const id = crypto.randomUUID()
    const timer = setTimeout(() => {
      pending.delete(id)
      reject(new Error('Storage did not respond. Restart the app before making more changes.'))
    }, 20_000)
    pending.set(id, { resolve, reject, timer })
    try {
      port.postMessage(JSON.stringify({ id, action, payload }))
    } catch (error) {
      clearTimeout(timer)
      pending.delete(id)
      reject(error)
    }
  })
}

export async function loadHistory(): Promise<unknown> {
  if (isAndroidApp()) return nativeRequest('load')
  const raw = localStorage.getItem(STORAGE_KEY)
  return raw === null ? { version: 1, workouts: [] } : JSON.parse(raw)
}

export async function saveHistory(data: unknown): Promise<void> {
  if (isAndroidApp()) await nativeRequest('save', data)
  else localStorage.setItem(STORAGE_KEY, JSON.stringify(data))
}

import assert from 'node:assert/strict'
import { test } from 'node:test'
import { isAndroidApp, loadHistory, saveHistory, STORAGE_KEY } from '../src/storage.ts'

test('browser history round-trip keeps the existing storage key and schema', async () => {
  const entries = new Map()
  globalThis.window = { location: { origin: 'http://localhost:5173' } }
  globalThis.localStorage = {
    getItem: key => entries.get(key) ?? null,
    setItem: (key, value) => entries.set(key, value),
  }
  assert.equal(isAndroidApp(), false)
  assert.deepEqual(await loadHistory(), { version: 1, workouts: [] })
  const data = { version: 1, workouts: [{ date: '2026-12-01', exercises: [] }] }
  await saveHistory(data)
  assert.deepEqual(JSON.parse(entries.get(STORAGE_KEY)), data)
  assert.deepEqual(await loadHistory(), data)
})

test('Android waits for the matching database acknowledgement and rejects failed saves', async () => {
  let request
  const port = { onmessage: null, postMessage: value => { request = JSON.parse(value) } }
  globalThis.window = {
    location: { origin: 'https://appassets.androidplatform.net' },
    WorkoutNative: port,
  }
  const data = { version: 1, workouts: [] }
  let complete = false
  const save = saveHistory(data).then(() => { complete = true })
  await Promise.resolve()
  assert.equal(complete, false)
  assert.equal(request.action, 'save')
  assert.deepEqual(request.payload, data)
  port.onmessage({ data: JSON.stringify({ id: 'unrelated', ok: true }) })
  assert.equal(complete, false)
  port.onmessage({ data: JSON.stringify({ id: request.id, ok: true }) })
  await save
  assert.equal(complete, true)

  const failed = saveHistory(data)
  port.onmessage({ data: JSON.stringify({ id: request.id, ok: false, error: 'Database failed' }) })
  await assert.rejects(failed, /Database failed/)
})

test('Android never silently falls back to localStorage when the bridge is unavailable', async () => {
  globalThis.window = { location: { origin: 'https://appassets.androidplatform.net' } }
  await assert.rejects(loadHistory(), /Android storage is unavailable/)
  await assert.rejects(saveHistory({}), /Android storage is unavailable/)
})

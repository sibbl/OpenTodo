import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { mkdtempSync, readFileSync, rmSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'vitest'
import { fileURLToPath } from 'node:url'
import { runInNewContext } from 'node:vm'
import { IDBFactory } from 'fake-indexeddb'

const dir = mkdtempSync(join(tmpdir(), 'combined-habits-'))
const file = join(dir, 'adapter.js')
execFileSync(process.execPath, [fileURLToPath(new URL('./build-combined-habits.mjs', import.meta.url)), file])
const script = readFileSync(file, 'utf8')
rmSync(dir, { recursive: true })

const today = '2026-12-19'
const publication = { today, locked: false, actions: ['complete'], count: 2 }

async function fixture(background = false, syncOnly = false) {
  const indexedDB = new IDBFactory()
  await new Promise((resolve, reject) => {
    const open = indexedDB.open('opentodo', 1)
    open.onupgradeneeded = () => {
      open.result.createObjectStore('habitTallies')
      const outbox = open.result.createObjectStore('outbox')
      if (syncOnly) outbox.put({}, 1)
      open.result.createObjectStore('userPrefs').put({ day_parts: 'on' }, 'me')
      open.result.createObjectStore('tasks', { keyPath: 'id' }).put({
        id: 'a', title: 'Read', day_part: 'morning', habit: true, recurrence: 'every day', due: { date: today },
      })
    }
    open.onerror = () => reject(open.error)
    open.onsuccess = () => { open.result.close(); resolve() }
  })
  const messages = []
  const window = {
    opentodoShell: Object.freeze({
      capabilities: background ? ['widgets', 'background'] : ['widgets'],
      publishWidget: json => messages.push(JSON.parse(json)),
      clearWidgets: () => messages.push('clear'),
      backgroundDone: result => messages.push(result),
    }),
  }
  window.top = window
  const location = new URL(syncOnly ? 'https://example.test/' : 'https://example.test/habits?habit=a@' + today + ':check')
  const requests = []
  const document = { querySelector: () => { requests.push('module'); return null } }
  runInNewContext(script, { URL, location, window, indexedDB, document, setTimeout, clearTimeout })
  const shell = window.opentodoShell
  return { shell, messages, requests, publish: data => shell.publishWidget(JSON.stringify(data)) }
}

test('1.24 gets shared history, visible links never write', async () => {
  const { shell, messages, requests, publish } = await fixture()
  publish(publication)
  await shell.backgroundDone()
  assert.deepEqual(messages[0].actions, ['complete', 'habit-check'])
  assert.equal(messages[0].count, 2)
  assert.equal(messages[0].habits[0].title, 'Read')
  assert.equal(messages[0].habits[0].days.length, 28)
  assert.deepEqual(requests, [])
})

test('native empty publications and acknowledgements pass through unchanged', async () => {
  const { shell, messages, requests, publish } = await fixture(true)
  const native = { ...publication, habits: [] }
  publish(native)
  const result = JSON.stringify({ habits: ['a'] })
  await shell.backgroundDone(result)
  assert.deepEqual(messages, [native, result])
  assert.deepEqual(requests, [])
})

for (const lock of [true, false]) test('cancel stale reads on ' + (lock ? 'lock' : 'clear'), async () => {
  const { shell, messages, requests, publish } = await fixture(true)
  publish(publication)
  if (lock) publish({ locked: true, today })
  else shell.clearWidgets()
  await shell.backgroundDone()
  await new Promise(resolve => setTimeout(resolve, 30))
  assert.deepEqual(messages, [lock ? { locked: true, today, habits: [] } : 'clear', undefined])
  assert.deepEqual(requests, [])
})

test('unavailable engine never acknowledges a check-in', async () => {
  const { shell, messages, requests, publish } = await fixture(true)
  publish(publication)
  await shell.backgroundDone()
  assert.deepEqual(requests, ['module'])
  assert.equal(messages.at(-1), undefined)
})

test('a late first publication still reaches the habit action before the worker closes', async () => {
  const { shell, messages, requests, publish } = await fixture(true)
  const done = shell.backgroundDone()
  publish(publication)
  await done
  assert.deepEqual(requests, ['module'])
  assert.equal(messages[0].habits[0].title, 'Read')
  assert.equal(messages.at(-1), undefined)
})

for (const ready of [true, false]) test('a sync-only refresh retries unsent work even if widget publication is ' + (ready ? 'ready' : 'late'), async () => {
  const { shell, messages, requests, publish } = await fixture(true, true)
  if (ready) publish(publication)
  await shell.backgroundDone()
  assert.deepEqual(requests, [])
  assert.deepEqual(JSON.parse(messages.at(-1)), { syncPending: true })
})

test('unlocked stock publications carry flexible day parts and the account setting', async () => {
  const { shell, messages, publish } = await fixture()
  publish({ ...publication, tasks: [{ id: 'a' }] })
  await shell.backgroundDone()
  assert.equal(messages[0].wearDayParts, true)
  assert.equal(messages[0].tasks[0].dayPart, 'morning')
})

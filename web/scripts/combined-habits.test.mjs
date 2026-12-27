import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { mkdtempSync, readFileSync, rmSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'vitest'
import { fileURLToPath } from 'node:url'
import { runInNewContext } from 'node:vm'
import { IDBFactory } from 'fake-indexeddb'
import { occurrenceId } from '../src/lib/ids'

const dir = mkdtempSync(join(tmpdir(), 'combined-habits-'))
const file = join(dir, 'adapter.js')
execFileSync(process.execPath, [fileURLToPath(new URL('./build-combined-habits.mjs', import.meta.url)), file])
const script = readFileSync(file, 'utf8')
rmSync(dir, { recursive: true })

const today = '2026-12-19'
const publication = { today, locked: false, actions: ['complete'], count: 2 }

async function fixture(mode = 'visible', answered = true) {
  const background = mode !== 'visible'
  const syncOnly = mode === 'sync'
  const done = mode === 'done'
  const watch = mode === 'watch'
  const indexedDB = new IDBFactory()
  await new Promise((resolve, reject) => {
    const open = indexedDB.open('opentodo', 1)
    open.onupgradeneeded = () => {
      open.result.createObjectStore('habitTallies')
      const outbox = open.result.createObjectStore('outbox')
      if (syncOnly || done) outbox.put({}, 1)
      open.result.createObjectStore('reminders').put({ id: 'notice', kind: 'absolute', task_id: 'a' }, 'notice')
      open.result.createObjectStore('userPrefs').put({ day_parts: 'on' }, 'me')
      open.result.createObjectStore('tasks', { keyPath: 'id' }).put({
        id: 'a', title: 'Read', day_part: 'morning', habit: true, recurrence: 'every day', due: { date: today },
      })
      if (done && answered) open.transaction.objectStore('tasks').put({
        id: occurrenceId('a', today), series_id: 'a', occurrence_date: today, completed_at: Date.now(),
      })
    }
    open.onerror = () => reject(open.error)
    open.onsuccess = () => { open.result.close(); resolve() }
  })
  const messages = []
  const withdrawals = []
  const schedules = []
  const window = {
    opentodoShell: Object.freeze({
      capabilities: background ? ['widgets', 'reminders', 'withdraw-reminders', 'background', ...(watch ? ['wear-action'] : [])] : ['widgets'],
      wearAction: async () => JSON.stringify({ id: 'watch', action: JSON.stringify({ kind: 'habit', id: 'a', date: today, checked: true }) }),
      scheduleReminders: async json => { schedules.push(JSON.parse(json)); return 'granted' },
      withdrawReminders: json => withdrawals.push(JSON.parse(json)),
      publishWidget: json => messages.push(JSON.parse(json)),
      clearWidgets: () => messages.push('clear'),
      backgroundDone: result => messages.push(result),
    }),
  }
  window.top = window
  const location = new URL(watch ? 'https://example.test/?wearAction=1' : done ? 'https://example.test/?reminder=notice&action=done&at=1' :
    syncOnly ? 'https://example.test/' : 'https://example.test/habits?habit=a@' + today + ':check')
  const requests = []
  const document = { querySelector: () => { requests.push('module'); return null } }
  runInNewContext(script, { URL, TextEncoder, location, window, indexedDB, document, setTimeout, clearTimeout })
  const shell = window.opentodoShell
  return { shell, messages, requests, withdrawals, schedules, indexedDB, publish: data => shell.publishWidget(JSON.stringify(data)) }
}

test('a stock server publishes the same weekly check through Sunday then opens a new week', async () => {
  const { indexedDB, publish, messages } = await fixture()
  await new Promise((resolve, reject) => {
    const open = indexedDB.open('opentodo')
    open.onerror = () => reject(open.error)
    open.onsuccess = () => {
      const tx = open.result.transaction('tasks', 'readwrite')
      const tasks = tx.objectStore('tasks')
      tasks.put({ id: 'b', title: 'Avoid', habit: true, habit_mode: 'avoid', recurrence: 'every day', due: { date: today } })
      tasks.put({ id: 'a', title: 'Read', habit: true, recurrence: 'every week', due: { date: '2026-12-26' } })
      tasks.put({ id: occurrenceId('a', today), series_id: 'a', occurrence_date: today, completed_at: Date.now() })
      tx.oncomplete = () => { open.result.close(); resolve() }
      tx.onabort = () => reject(tx.error)
    }
  })
  for (const [date, weekStart, checked] of [['2026-12-20', 1, true], ['2026-12-20', 0, false], ['2026-12-21', 1, false]]) {
    const count = messages.length
    publish({ ...publication, today: date, calendar: { weekStart } })
    for (let i = 0; i < 100 && messages.length === count; i++) await new Promise(resolve => setTimeout(resolve, 10))
    assert.deepEqual(messages[count].habits.map(h => h.id), ['a'])
    const row = messages[count].habits[0]
    assert.equal(row.checked, checked)
    assert.equal(row.checkedOn, checked ? today : undefined)
    if (checked) assert.equal(row.cycleEnd, '2026-12-20')
  }
})

test('a later unlocked refresh still lets the worker load the dated action exactly once', async () => {
  const { shell, requests, publish, messages } = await fixture('widget')
  publish(publication)
  const done = shell.backgroundDone()
  publish({ ...publication, count: 3 })
  await done
  assert.equal(messages[0]?.count, 3)
  assert.equal(messages[0]?.habits?.[0]?.id, 'a')
  assert.deepEqual(requests, ['module'])
})

test('a saved Done withdraws the answered reminder and requests only a sync', async () => {
  const { shell, messages, withdrawals, requests, publish } = await fixture('done')
  publish(publication)
  await shell.backgroundDone()
  assert.deepEqual(JSON.parse(messages.at(-1)), { syncPending: true })
  assert.equal(withdrawals.at(-1)[0].id, 'notice')
  assert.deepEqual(requests, [])
})

test('Done can finish before the first widget update without leaving its reminder on screen', async () => {
  const { shell, messages, withdrawals, publish } = await fixture('done')
  const done = shell.backgroundDone()
  await new Promise(resolve => setTimeout(resolve, 10))
  publish(publication)
  await done
  assert.equal(withdrawals.at(-1)?.[0].id, 'notice')
  assert.equal(messages[0]?.habits?.[0]?.checked, true)
  assert.deepEqual(JSON.parse(messages.at(-1)), { syncPending: true })
})

test('Done refreshes an earlier unchecked publication after the engine saves', async () => {
  const { shell, messages, withdrawals, indexedDB, publish } = await fixture('done', false)
  publish(publication)
  await new Promise((resolve, reject) => {
    const open = indexedDB.open('opentodo')
    open.onerror = () => reject(open.error)
    open.onsuccess = () => {
      const tx = open.result.transaction('tasks', 'readwrite')
      tx.objectStore('tasks').put({
        id: occurrenceId('a', today), series_id: 'a', occurrence_date: today, completed_at: Date.now(),
      })
      tx.oncomplete = resolve
      tx.onabort = () => reject(tx.error)
      open.result.close()
    }
  })
  assert.equal(messages[0]?.habits?.[0]?.checked, false)
  await shell.backgroundDone()
  assert.equal(withdrawals.at(-1)?.[0].id, 'notice')
  assert.equal(messages.at(-2)?.habits?.[0]?.checked, true)
})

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
  const { shell, messages, requests, publish } = await fixture('widget')
  const native = { ...publication, habits: [] }
  publish(native)
  const result = JSON.stringify({ habits: ['a'] })
  await shell.backgroundDone(result)
  assert.deepEqual(messages, [native, result])
  assert.deepEqual(requests, [])
})

for (const lock of [true, false]) test('cancel stale reads on ' + (lock ? 'lock' : 'clear'), async () => {
  const { shell, messages, requests, publish } = await fixture('widget')
  publish(publication)
  if (lock) publish({ locked: true, today })
  else shell.clearWidgets()
  await shell.backgroundDone()
  await new Promise(resolve => setTimeout(resolve, 30))
  assert.deepEqual(messages, [lock ? { locked: true, today, habits: [] } : 'clear', undefined])
  assert.deepEqual(requests, [])
})

test('a later unlocked account never inherits a previous hidden action', async () => {
  const { shell, messages, requests, publish } = await fixture('widget')
  publish(publication)
  shell.clearWidgets()
  publish(publication)
  await shell.backgroundDone()
  assert.equal(messages[0], 'clear')
  assert.equal(messages[1].habits[0].title, 'Read')
  assert.deepEqual(requests, [])
  assert.equal(messages.at(-1), undefined)
})

test('unavailable engine never acknowledges a check-in', async () => {
  const { shell, messages, requests, publish } = await fixture('widget')
  publish(publication)
  await shell.backgroundDone()
  assert.deepEqual(requests, ['module'])
  assert.equal(messages.at(-1), undefined)
})

test('a watch check-in in the offline copy also waits for its first unlocked publication', async () => {
  const { shell, requests, publish } = await fixture('watch')
  const done = shell.backgroundDone()
  await new Promise(resolve => setTimeout(resolve, 5))
  publish(publication)
  await done
  assert.deepEqual(requests, ['module'])
})

test('a late first publication still reaches the habit action before the worker closes', async () => {
  const { shell, messages, requests, publish } = await fixture('widget')
  const done = shell.backgroundDone()
  publish(publication)
  await done
  assert.deepEqual(requests, ['module'])
  assert.equal(messages[0].habits[0].title, 'Read')
  assert.equal(messages.at(-1), undefined)
})

for (const ready of [true, false]) test('a sync-only refresh retries unsent work even if widget publication is ' + (ready ? 'ready' : 'late'), async () => {
  const { shell, messages, requests, publish } = await fixture('sync')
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

test('stock background Done retires only alarms for the checked day before closing', async () => {
  const { shell, schedules, publish } = await fixture('done')
  const evening = new Date(today + 'T20:00:00').getTime()
  const notice = { id: 'notice', taskId: 'a', fireAt: evening }
  const open = { ...notice, taskId: 'b', id: 'other', silent: true }
  const next = { ...notice, id: 'later', fireAt: evening + 86400000 }
  publish(publication)
  assert.equal(await shell.scheduleReminders(JSON.stringify([notice, open, next])), 'granted')
  await shell.backgroundDone()
  assert.deepEqual(schedules.at(-1), [open, next])
})

test('an unchecked habit, cleared schedule or lock cannot replay an earlier schedule', async () => {
  for (const mode of ['open', 'off', 'locked']) {
    const { shell, schedules, publish } = await fixture('done', mode !== 'open')
    publish(publication)
    const list = [{ id: 'notice', taskId: 'a', fireAt: new Date(today + 'T20:00:00').getTime() }]
    await shell.scheduleReminders(JSON.stringify(list))
    if (mode === 'off') await shell.scheduleReminders('[]')
    if (mode === 'locked') publish({ ...publication, locked: true })
    await shell.backgroundDone()
    assert.deepEqual(schedules, mode === 'off' ? [list, []] : [list])
  }
})

// @vitest-environment happy-dom
import 'fake-indexeddb/auto'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { addDaysISO, logicalToday } from './dates'
import { db } from './db'
import { resetModuleState } from './moduleState'
import { startBackgroundRun } from './shellBackground'
import { publishEncryption } from './e2ee'
import { createHabit } from './habitActions'
import { createProject, createTask, resetDeviceId, setTaskCompleted, updateTask } from './ops'
import { setCurrentUserId } from './sharing'
import { handleShellUrl, wearActionSaved } from './shellActions'
import { applyPendingWearAction } from './shellWearAction'

const request = '07767ca5-c252-4b79-862c-fce47c317850'
const next = '40047ca5-c252-4b79-862c-fce47c317851'

function payload(action: unknown, id = request) {
  return JSON.stringify({ id, action: JSON.stringify(action) })
}

function phone(action: unknown, id = request) {
  window.opentodoShell = { bridge: 2, platform: 'android', app: '1.17.2-test', capabilities: ['background', 'wear-action'], wearAction: async () => payload(action, id) }
}

beforeEach(async () => {
  await db.delete()
  await db.open()
  resetDeviceId()
  await setCurrentUserId('wear-test')
})
afterEach(() => {
  delete window.opentodoShell
  publishEncryption({ enabled: false })
  vi.restoreAllMocks()
})

it('writes only selected fields through the outbox and acknowledges replay without overwriting newer edits', async () => {
  const id = await createTask({ title: 'Initial', due: { date: '2026-12-10', time: '10:00' }, priority: 2 })
  await db.outbox.clear()
  phone({ kind: 'edit', id, title: 'From watch', dueDate: null, priority: 4, labels: [], projectId: null, fields: ['title'] })
  const loc = { pathname: '/', search: '?wearAction=1', hash: '' } as Location
  const replaceState = vi.fn()
  const hist = { replaceState } as unknown as History
  await handleShellUrl(() => false, loc, hist)
  expect(replaceState).toHaveBeenCalledWith(undefined, '', '/')
  expect(wearActionSaved()).toEqual({ id: request, status: 'applied' })
  expect(await db.tasks.get(id)).toMatchObject({ title: 'From watch', priority: 2, due: { date: '2026-12-10', time: '10:00' } })
  expect((await db.outbox.toArray()).map((o) => [o.entityId, o.field])).toEqual([[id, 'title']])

  await updateTask(id, { title: 'Newer phone edit' })
  const outbox = await db.outbox.toArray()
  expect(await applyPendingWearAction(() => false)).toEqual({ id: request, status: 'applied' })
  expect((await db.tasks.get(id))?.title).toBe('Newer phone edit')
  expect(await db.outbox.toArray()).toEqual(outbox)
})

it('reopens queued legacy tasks through the operation log', async () => {
  const id = await createTask({ title: 'Reopen me' })
  await setTaskCompleted(id, true)
  await db.outbox.clear()
  phone({ kind: 'legacyEdit', id, patch: { completed_at: null } })
  expect(await applyPendingWearAction(() => false)).toEqual({ id: request, status: 'applied' })
  expect((await db.tasks.get(id))?.completed_at).toBeNull()
  expect((await db.outbox.toArray()).some((o) => o.field === 'completed_at' && o.entityId === id && o.value === null)).toBe(true)
})

it('acknowledges a saved watch habit and requests only sync with an unsent outbox', async () => {
  resetModuleState()
  const habit = await createHabit({ title: 'Walk', rule: 'every day', tiny: '', anchor: '', part: null })
  await db.outbox.clear()
  phone({ kind: 'habit', id: habit!.id, checked: true, date: logicalToday() })
  const done = vi.fn()
  window.opentodoShell!.backgroundDone = done
  const search = '?wearAction=1'
  await handleShellUrl(() => false, { pathname: '/', search, hash: '' } as Location, { replaceState() {} } as unknown as History)
  let time = 0
  await startBackgroundRun({ search, now: () => time, sleep: async ms => { time += ms } })
  expect(await db.outbox.count()).toBeGreaterThan(0)
  expect(JSON.parse(done.mock.calls[0][0])).toMatchObject({ wear: { id: request, status: 'applied' }, syncPending: true })
})

it('records and clears a dated habit using the existing habit rules', async () => {
  const today = logicalToday()
  const date = addDaysISO(today, -1)
  const habit = await createHabit({ title: 'Walk', rule: 'every day', tiny: '', anchor: '', part: null })
  expect(habit).not.toBeNull()
  const id = habit!.id
  await updateTask(id, { due: { date }, created_at: Date.now() - 3 * 86_400_000 })
  await db.outbox.clear()
  phone({ kind: 'habit', id, checked: true, date })
  expect(await applyPendingWearAction(() => false)).toEqual({ id: request, status: 'applied' })
  const record = (await db.tasks.toArray()).find((task) => task.series_id === id && task.completed_at != null)
  expect(record?.due?.date).toBe(date)
  expect(await db.outbox.count()).toBeGreaterThan(0)
  phone({ kind: 'legacyHabit', id, patch: { date, state: 'clear' } }, next)
  expect(await applyPendingWearAction(() => false)).toEqual({ id: next, status: 'applied' })
  expect((await db.tasks.get(record!.id))?.deleted_at).toBeTruthy()
})

it('rejects invalid destinations, and leaves locked or browser sessions unchanged', async () => {
  const id = await createTask({ title: 'Keep me' })
  await db.outbox.clear()
  phone({ kind: 'edit', id, title: 'Changed', projectId: 'missing', fields: ['title', 'project_id'] })
  expect(await applyPendingWearAction(() => false)).toEqual({ id: request, status: 'rejected' })
  phone({ kind: 'edit', id, title: 'Changed', fields: ['title'] })
  publishEncryption({ enabled: true })
  expect(await applyPendingWearAction(() => false)).toBeUndefined()
  delete window.opentodoShell
  publishEncryption({ enabled: false })
  expect(await applyPendingWearAction(() => false)).toBeUndefined()
  expect((await db.tasks.get(id))?.title).toBe('Keep me')
  expect(await db.outbox.count()).toBe(0)
})

it('sets a dated amount exactly and records one local batch across concurrent deliveries', async () => {
  const date = logicalToday()
  const habit = await createHabit({
    title: 'Drink water', rule: 'every day', tiny: '', anchor: '', part: null,
    amount: { goal: 5, unit: 'glasses', step: 1 },
  })
  await db.outbox.clear()
  phone({ kind: 'habit', id: habit!.id, date, checked: false, amount: 3 })
  const results = await Promise.all([applyPendingWearAction(() => false), applyPendingWearAction(() => false)])
  expect(results).toEqual([{ id: request, status: 'applied' }, { id: request, status: 'applied' }])
  expect(await db.habitTallies.toArray()).toMatchObject([{ date, count: 3 }])
  expect((await db.outbox.toArray()).filter((op) => op.entity === 'habit_tally' && op.field === 'count')).toHaveLength(1)
})

it('changes a project through the same subtree move as a phone edit', async () => {
  const project = await createProject({ name: 'Field work' })
  const id = await createTask({ title: 'Field notes' })
  const child = await createTask({ title: 'Checklist', parent_id: id })
  await db.outbox.clear()
  phone({ kind: 'edit', id, projectId: project, fields: ['project_id'] })
  expect(await applyPendingWearAction(() => false)).toEqual({ id: request, status: 'applied' })
  expect((await db.tasks.get(id))?.project_id).toBe(project)
  expect((await db.tasks.get(child))?.project_id).toBe(project)
  expect((await db.outbox.toArray()).filter((op) => op.field === 'project_id').map((op) => op.entityId).sort()).toEqual([id, child].sort())
})

it('rejects edits from a watch snapshot after the project becomes read-only', async () => {
  const projectId = await createProject({ name: 'Shared' })
  const id = await createTask({ title: 'Read only', project_id: projectId })
  await db.memberships.put({ projectId, role: 'viewer', ownerId: 'owner', members: [] })
  await db.outbox.clear()
  phone({ kind: 'edit', id, title: 'Changed', fields: ['title'] })
  expect(await applyPendingWearAction(() => false)).toEqual({ id: request, status: 'rejected' })
  expect((await db.tasks.get(id))?.title).toBe('Read only')
  expect(await db.outbox.count()).toBe(0)
})

it('uses the receipt day for a legacy habit tap that carried no date', async () => {
  const date = addDaysISO(logicalToday(), -1)
  const habit = await createHabit({ title: 'Walk yesterday', rule: 'every day', tiny: '', anchor: '', part: null })
  await updateTask(habit!.id, { due: { date }, created_at: Date.now() - 3 * 86_400_000 })
  phone({ kind: 'habit', id: habit!.id, checked: true })
  window.opentodoShell!.wearAction = async () => JSON.stringify({
    id: request, action: JSON.stringify({ kind: 'habit', id: habit!.id, checked: true }),
    receivedAt: new Date(`${date}T12:00:00`).getTime(),
  })
  expect(await applyPendingWearAction(() => false)).toEqual({ id: request, status: 'applied' })
  const record = (await db.tasks.toArray()).find((task) => task.series_id === habit!.id && task.completed_at != null)
  expect(record?.due?.date).toBe(date)
})

it('keeps the selected calendar day and minute on delayed Wear captures', async () => {
  const { parse } = await import('./nlp/parse')
  for (const language of ['en', 'de'] as const) {
    const ctx = { today: '2026-12-24', now: '13:00', languages: [language], projects: [] }
    expect(parse('2026-12-22 00:00 Coffee 14:30', ctx).due).toEqual({ date: '2026-12-22', time: '00:00' })
    expect(parse('2026-12-23 14:35 Coffee p2', ctx).title).toBe('Coffee')
  }
})

it('saves a repeating task time and its receipt together when the series rules load', async () => {
  const date = logicalToday()
  const id = await createTask({ title: 'Read', recurrence: 'every day', due: { date, time: '09:00' } })
  await db.outbox.clear()
  phone({ kind: 'edit', id, fields: ['due'], dueDate: date, dueTime: '20:15' })
  // A cold browser finishes the dynamic import in a later event loop turn.
  vi.doMock(import('./seriesPlan'), async (load) => {
    await new Promise(resolve => setTimeout(resolve, 0))
    return load()
  })
  try {
    expect(await applyPendingWearAction(() => false)).toEqual({ id: request, status: 'applied' })
  } finally {
    vi.doUnmock('./seriesPlan')
  }
  expect((await db.tasks.get(id))?.due).toEqual({ date, time: '20:15' })
  expect((await db.outbox.toArray()).map(o => o.field)).toEqual(['due'])

  await updateTask(id, { due: { date, time: '21:00' } })
  const saved = await db.outbox.toArray()
  expect(await applyPendingWearAction(() => false)).toEqual({ id: request, status: 'applied' })
  expect((await db.tasks.get(id))?.due).toEqual({ date, time: '21:00' })
  expect(await db.outbox.toArray()).toEqual(saved)
})

it('changes just the due time, ignores a replay and clears the time without clearing the day', async () => {
  const date = '2026-12-22'
  const id = await createTask({ title: 'Coffee', due: { date, time: '09:00' }, priority: 2 })
  await db.outbox.clear()
  const edit = { kind: 'edit', id, title: 'Stale', priority: 4, fields: ['due'], dueDate: date, dueTime: '00:00' }
  phone(edit)
  await applyPendingWearAction(() => false)
  expect(await db.tasks.get(id)).toMatchObject({ title: 'Coffee', priority: 2, due: { date, time: '00:00' } })
  expect((await db.outbox.toArray()).map(o => o.field)).toEqual(['due'])
  phone({ ...edit, dueTime: null }, next)
  await applyPendingWearAction(() => false)
  phone(edit)
  await applyPendingWearAction(() => false)
  expect((await db.tasks.get(id))?.due).toEqual({ date })
})

it('creates a flexible morning once, then switches between the evening and an exact time', async () => {
  const date = '2026-12-23'
  const id = 'a6dbeeb7-ea74-40c8-8da5-79f998dcc137'
  const add = { kind: 'add', id, text: 'Coffee', dueDate: date, dayPart: 'morning' }
  phone(add)
  expect(await applyPendingWearAction(() => false)).toEqual({ id: request, status: 'applied' })
  expect(await db.tasks.get(id)).toMatchObject({ title: 'Coffee', due: { date }, day_part: 'morning' })
  const edit = { kind: 'edit', id, dueDate: date, fields: ['due'] }
  phone({ ...edit, dayPart: 'evening' }, next)
  await applyPendingWearAction(() => false)
  expect(await db.tasks.get(id)).toMatchObject({ evening: true, day_part: null })
  phone({ ...edit, dayPart: null, dueTime: '14:35' }, 'f6ccec46-d0da-4c7a-844e-cea574647cb4')
  await applyPendingWearAction(() => false)
  phone(add)
  await applyPendingWearAction(() => false)
  expect(await db.tasks.count()).toBe(1)
  expect(await db.tasks.get(id)).toMatchObject({ evening: false, day_part: null, due: { date, time: '14:35' } })
})

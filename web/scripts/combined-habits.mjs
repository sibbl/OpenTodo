import { logicalDay } from '../src/lib/dates'
import { dayPartOf, dayPartsOn } from '../src/lib/dayParts'
import { editableDay, habitDays } from '../src/lib/habits'
import { canEditTask } from '../src/lib/sharing'
import { taskEdit } from '../src/lib/shellWearAction'
import { shellHabits, shellWithdrawals } from '../src/lib/shellPublish'

function readDatabase(read) {
  return new Promise((resolve, reject) => {
    const open = indexedDB.open('opentodo')
    open.onupgradeneeded = () => open.transaction.abort()
    open.onerror = () => reject(open.error)
    open.onsuccess = () => {
      const db = open.result
      try {
        read(db, resolve, reject)
      } catch (error) {
        reject(error)
      } finally {
        db.close()
      }
    }
  })
}

function snapshot(data, run, withdraw = false) {
  return readDatabase((db, resolve, reject) => {
    const prefs = db.objectStoreNames.contains('userPrefs')
    const notices = withdraw && db.objectStoreNames.contains('reminders')
    const tx = db.transaction(['tasks', 'habitTallies', ...(prefs ? ['userPrefs'] : []), ...(notices ? ['reminders'] : [])], 'readonly')
    const account = prefs && tx.objectStore('userPrefs').get('me')
    const reminders = notices && tx.objectStore('reminders').getAll()
    const tasks = tx.objectStore('tasks').getAll()
    const tallies = tx.objectStore('habitTallies').getAll()
    tx.onabort = () => reject(tx.error)
    tx.oncomplete = () => resolve([tasks.result, tallies.result, account?.result, reminders?.result])
  }).then(([tasks, tallies, prefs, reminders]) => {
    const weekStart = data.calendar?.weekStart
    // A newer server may include avoidance habits, which have no positive check-in.
    const habits = shellHabits(tasks.filter(task => task.habit_mode !== 'avoid'), tallies, data.today, false, weekStart)
    const series = run && tasks.find(task => task.id === run.id)
    const day = series && habitDays(series, tasks, run.date, run.date, data.today, { tallies, weekStart })[0]
    if (!run) {
      data.wearDayParts = dayPartsOn(prefs)
      const parts = new Map(tasks.map(t => [t.id, dayPartOf(t)]))
      for (const list of [data, data.upcoming, data.inbox, ...(data.projects ?? []), ...(data.views ?? [])]) {
        for (const row of list?.tasks ?? []) {
          const part = parts.get(row.id)
          if (part) row.dayPart = part
        }
      }
    }
    // Stock web apps can debounce their withdrawal until after the hidden page is closed.
    const checked = new Set(habits.filter(h => h.checked).map(h => h.id))
    const withdrawals = reminders && checked.size
      ? shellWithdrawals(reminders.filter(r => checked.has(r.task_id)), tasks, Date.now()) : []
    return { habits, day, due: series?.due?.date, withdrawals }
  })
}

// Stock servers finish their sync before we can apply the widget action. Give the
// running web engine time to send its new ops before Android destroys the WebView.
function syncPending() {
  return readDatabase((db, resolve, reject) => {
    const count = db.transaction('outbox', 'readonly').objectStore('outbox').count()
    count.onsuccess = () => resolve(count.result > 0)
    count.onerror = () => reject(count.error)
  })
}

async function waitForSync() {
  const until = Date.now() + 5000
  while (await syncPending()) {
    if (!navigator.onLine || Date.now() >= until) return false
    await new Promise(resolve => setTimeout(resolve, 200))
  }
  return true
}

// Capture only the action the hidden worker opened. Visible deep links never write.
async function intent(shell, url) {
  if (!shell.capabilities.includes('background')) return
  const params = url.searchParams
  if (shell.capabilities.includes('wear-action') && params.get('wearAction') === '1') {
    const request = JSON.parse(await shell.wearAction())
    const action = JSON.parse(request.action)
    if (action.kind === 'add' && action.dayPart) {
      return { edit: { ...action, fields: ['due'] }, wear: request.id }
    }
    if (action.kind === 'edit' && Array.isArray(action.fields) && action.fields.includes('due')) {
      return { edit: action, wear: request.id }
    }
    if (action.kind !== 'habit' || typeof action.checked !== 'boolean') return
    return { ...action, op: action.checked ? 'check' : 'uncheck', wear: request.id }
  }
  if (url.pathname !== '/habits') return
  const entry = params.get('habit')
  const match = /^(.+)@(\d{4}-\d{2}-\d{2}):(check|tiny|uncheck)(?:~([\d.eE+-]+))?$/.exec(entry)
  if (match) return { entry, id: match[1], date: match[2], op: match[3], amount: match[4] && Number(match[4]) }
}

// Use the same module as the running web app, including its session, undo and op log.
// The hash differs between release binaries. Resolve it from this page's entry point.
async function entry() {
  const src = document.querySelector('script[type="module"][src^="/assets/main-"]')?.src
  if (!src || new URL(src).origin !== location.origin) return
  const main = await fetch(src, { cache: 'force-cache', redirect: 'error' })
  if (!main.ok) return
  return main.text()
}

async function actions() {
  const file = (await entry())?.match(/\bhabitActions-[\w-]+\.js/)?.[0]
  if (!file) return
  const chunk = await import(location.origin + '/assets/' + file)
  return Object.values(chunk).find(api => ['checkIn', 'uncheckToday', 'setPastDay', 'changeAmount']
    .every(method => typeof api?.[method] === 'function'))
}

// Stock releases split updateTask and the live database into two shared chunks.
// Require a unique match for both. Never guess a minified name or open a second engine.
async function saveSchedule({ edit, wear }, current) {
  const patch = taskEdit(edit)
  if (!patch || !('due' in patch) || !edit.id || !wear) return 'rejected'
  const main = await entry()
  const ops = main?.match(/\buserPrefs-[\w-]+\.js/)?.[0]
  const core = main?.match(/\bMarkdownView-[\w-]+\.js/)?.[0]
  if (!ops || !core || main.includes('shellWearAction-')) return
  const load = file => import(location.origin + '/assets/' + file).then(Object.values)
  const writers = (await load(ops)).filter(fn => {
    if (typeof fn !== 'function' || fn.length !== 3) return false
    const code = Function.prototype.toString.call(fn)
    return code.includes('.tasks.get(') && code.includes('`project_id`in ') &&
      code.includes('.project_id!==') && code.includes('entity:`task`,entityId:') && code.includes('.changes,')
  })
  const stores = (await load(core)).filter(db => db?.name === 'opentodo' && db.tasks && db.outbox && db.meta)
  if (writers.length !== 1 || stores.length !== 1 || !current()) return
  const [db] = stores
  const [updateTask] = writers
  if (edit.kind === 'add') {
    const file = main.match(/\bshellQuickAdd-[\w-]+\.js/)?.[0]
    if (!file || !patch.due || !/^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i.test(edit.id)) return 'rejected'
    const api = (await load(file)).find(api => typeof api?.applyNotificationAdd === 'function')
    if (!api || !current()) return
    // Stock Quick Add deduplicates by task id. Retry the separate day-part write if interrupted.
    const saved = await api.applyNotificationAdd(patch.due.date + ' ' + edit.text, edit.id)
    if (saved !== edit.id) return 'rejected'
  }
  return db.transaction('rw', db.tables, async () => {
    const key = 'wear-action-receipts'
    const receipts = (await db.meta.get(key))?.value ?? []
    if (receipts.includes(wear)) return 'applied'
    const task = await db.tasks.get(edit.id)
    const members = new Map((await db.memberships.toArray()).map(m => [m.projectId, m]))
    if (!task || task.deleted_at || !canEditTask(task, members)) return 'rejected'
    if (patch.project_id) {
      const project = await db.projects.get(patch.project_id)
      if (!project || project.archived || project.deleted_at || !canEditTask(patch, members)) return 'rejected'
    }
    if (patch.workspace_id && !await db.workspaces.get(patch.workspace_id)) return 'rejected'
    if (!current()) return
    await updateTask(task.id, patch)
    await db.meta.put({ key, value: [...receipts.slice(-127), wear] })
    return 'applied'
  })
}

async function log(api, { habits, day, due }, { id, date, op, amount, wear }, today) {
  const habit = habits.find(h => h.id === id)
  if (!habit || !day) return false
  if (date < today && date !== due && !editableDay(day, today)) return op === 'uncheck' && amount == null && day.state === 'blank'
  if (habit.goal) {
    if (op === 'tiny') return false
    const target = op === 'uncheck' ? 0 : amount ?? (wear ? habit.goal : undefined)
    if (!Number.isFinite(target) || target < 0) return false
    if (target === 0 ? !day.amount : day.amount >= target) return true
    return !!await api.changeAmount(id, { exact: target }, { today, date })
  }
  if (amount != null) return false
  const kept = day.state === 'done' || day.state === 'tiny'
  const state = { check: 'done', tiny: 'tiny', uncheck: 'clear' }[op]
  if (state === day.state || (!kept && op === 'uncheck')) return true
  if (op === 'uncheck' && date === today) return !!await api.uncheckToday(id, Date.now(), today)
  if (kept || due > date || (date < today && date !== due) || day.state === 'missed' || day.state === 'blank') {
    return !!await api.setPastDay(id, date, state, Date.now(), today)
  }
  return !!await api.checkIn(id, op === 'tiny', { today: date })
}

function install(shell) {
  const url = new URL(location.href)
  let pending
  let latest
  let invalidated = false
  let finished = false
  let published
  const firstPublication = new Promise(resolve => { published = resolve })
  const withdraw = shell.capabilities.includes('withdraw-reminders') && !!shell.withdrawReminders
  const alarms = shell.capabilities.includes('background') && shell.capabilities.includes('reminders') && shell.scheduleReminders
  let schedule, savedHabits, rescheduled
  function invalidate() {
    schedule = savedHabits = undefined
    rescheduled?.()
    invalidated = true
    latest = pending = undefined
    published()
  }
  // A refresh supersedes a read for display. Only a privacy boundary or a native
  // handler taking over invalidates the tap for this hidden page.
  async function settle() {
    let read
    do { read = pending; await read } while (read !== pending)
  }
  const current = () => !invalidated && !!latest
  // Let the running engine move relative alarms to the next occurrence. A missed
  // occurrence can still project onto today. Retire only that firing, preserving
  // the engine's full privacy, sound and permission choices for every other row.
  async function finishAlarms() {
    if (!alarms) return
    await settle()
    if (!current() || !savedHabits || !schedule?.length) return
    const checked = new Map(savedHabits.filter(h => h.checked).map(h => [h.id, h]))
    const keep = schedule.filter(r => {
      const row = checked.get(r.taskId)
      if (!row) return true
      const day = logicalDay(r.fireAt, latest.dayStart ?? 0)
      return day !== latest.today && !(row.checkedOn <= day && day <= row.cycleEnd)
    })
    if (keep.length !== schedule.length) await shell.scheduleReminders(JSON.stringify(keep))
  }
  async function publishAfterSave() {
    // Reusing the pre-tap timestamp lets a concurrent refresh outrank the
    // new check even when it read the old state.
    if (current()) window.opentodoShell.publishWidget(JSON.stringify({ ...latest, updatedAt: Date.now() }))
    await settle()
  }
  window.opentodoShell = Object.freeze({
    ...shell,
    ...(alarms && {
      async scheduleReminders(json) {
        if (!invalidated) schedule = JSON.parse(json)
        const permission = await shell.scheduleReminders(json)
        rescheduled?.()
        return permission
      },
    }),
    clearWidgets() {
      invalidate()
      shell.clearWidgets()
    },
    publishWidget(json) {
      const data = JSON.parse(json)
      const native = Array.isArray(data.habits) || data.actions?.includes('habit-check')
      if (native || data.locked !== false || !data.today || !Array.isArray(data.actions)) {
        invalidate()
        if (native || !data.locked) return shell.publishWidget(json)
        return data.today ? shell.publishWidget(JSON.stringify({ ...data, habits: [] })) : shell.clearWidgets()
      }
      savedHabits = undefined
      latest = data
      published()
      const read = snapshot(data, undefined, withdraw).then(({ habits, withdrawals }) => {
        if (pending !== read) return
        savedHabits = habits
        if (withdrawals.length) shell.withdrawReminders(JSON.stringify(withdrawals))
        const enriched = JSON.stringify({ ...data, habits, actions: [...data.actions, 'habit-check'] })
        if (enriched.length > 512 * 1024) return shell.publishWidget(json)
        shell.publishWidget(enriched)
      }).catch(() => {
        if (pending === read) shell.publishWidget(json)
      })
      pending = read
    },
    async backgroundDone(json) {
      if (finished) return
      finished = true
      try {
        const result = JSON.parse(json || '{}')
        // Stock servers debounce the first publication. It can arrive after
        // backgroundDone on a busy device. A clear or lock ends the wait too.
        const widget = url.pathname === '/habits' && url.searchParams.has('habit')
        const watch = shell.capabilities.includes('wear-action') && url.searchParams.get('wearAction') === '1'
        const done = url.pathname === '/' && url.searchParams.has('reminder') && url.searchParams.get('action') === 'done'
        if (!pending && !result.habits && !result.wear && !result.failed &&
            shell.capabilities.includes('background') && (widget || watch || done)) {
          let timeout
          await Promise.race([firstPublication, new Promise(resolve => { timeout = setTimeout(resolve, 3000) })])
          clearTimeout(timeout)
        }
        await settle()
        if (result.failed || result.habits || result.wear) return
        // A stored Done needs only a sync retry, never another amount step.
        if (shell.capabilities.includes('background') && url.pathname === '/' && (!url.search || done)) {
          if (await syncPending().catch(() => true)) json = JSON.stringify({ ...result, syncPending: true })
          if (done) await publishAfterSave()
          return
        }
        if (!current()) return
        const run = await intent(shell, url)
        if (run?.edit) {
          const status = await saveSchedule(run, current)
          if (status) json = JSON.stringify({ ...result, wear: { id: run.wear, status }, combinedRefresh: status === 'applied' })
          return
        }
        if (!run || !current() || !/^\d{4}-\d{2}-\d{2}$/.test(run.date) || run.date > latest.today) return
        const api = await actions()
        if (!api || !current()) return
        const data = latest
        const before = await snapshot(data, run)
        if (!current() || !await log(api, before, run, data.today)) return
        const next = alarms && (schedule?.length || run.op === 'uncheck') && new Promise(resolve => { rescheduled = resolve })
        if (run.wear) {
          result.wear = { id: run.wear, status: 'applied' }
        } else {
          const { id, date, op, amount } = run
          result.habits = [{ id, date, op, amount }]
        }
        result.syncPending = true
        json = JSON.stringify(result)
        await publishAfterSave()
        if (next && current()) {
          let timeout
          await Promise.race([next, new Promise(resolve => { timeout = setTimeout(resolve, 2000) })])
          clearTimeout(timeout)
        }
        if (await waitForSync()) {
          delete result.syncPending
          json = JSON.stringify(result)
          await settle()
        }
      } catch {
        // Missing module or failed op. Leave the action unacknowledged for the worker.
      } finally {
        await finishAlarms().catch(() => undefined)
        shell.backgroundDone(json)
      }
    },
  })
}

if (window === window.top && window.opentodoShell) install(window.opentodoShell)

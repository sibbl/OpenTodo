// @vitest-environment happy-dom
import 'fake-indexeddb/auto'
import { afterEach, expect, it, vi } from 'vitest'
import { readFileSync } from 'node:fs'
import { db } from '../lib/db'
import { createProject, resetDeviceId } from '../lib/ops'
import type { User } from '../lib/types'
import { click, minWidthPx, render, waitFor } from '../ui/test-utils'
import { Shell } from './Shell'

const user: User = { id: 'u1', email: 'a@example.com', name: 'Ada', role: 'owner', createdAt: 0 }
const originalMedia = window.matchMedia
afterEach(() => { window.matchMedia = originalMedia; vi.unstubAllGlobals() })

it('opens a project shortcut in the Android overlay and saves its draft to that project', async () => {
  await db.delete()
  await db.open()
  resetDeviceId()
  window.matchMedia = (query) => ({
    ...originalMedia.call(window, query), matches: minWidthPx(query) <= 390,
    addEventListener() {}, removeEventListener() {}, addListener() {}, removeListener() {},
  })
  vi.stubGlobal('fetch', vi.fn(async () => new Response('{}', { status: 404 })))
  const project = await createProject({ name: 'Groceries' })
  const title = 'Milk & bread'
  history.replaceState(null, '', '/?' + new URLSearchParams({ add: title, project }))

  // Android injects this before Shell mounts. Older shells consume the project as a navigation link.
  const messages: string[] = []
  vi.stubGlobal('opentodoOverlay', { postMessage: (message: string) => messages.push(message) })
  const overlayActivity = readFileSync('../mobile/android/app/src/main/java/app/opentodo/QuickAddOverlayActivity.kt', 'utf8')
  const script = /fun overlayScript\(\): String = """([\s\S]*?)"""/.exec(overlayActivity)
  if (!script) throw new Error('Missing Android overlay document-start script')
  new Function(script[1])()
  document.dispatchEvent(new Event('DOMContentLoaded'))
  const view = await render(<Shell user={user} onLogout={() => {}} />)
  try {
    await waitFor(() => messages.includes('ready'), 'Android can show the quick-add sheet')
    expect(document.querySelector<HTMLTextAreaElement>('[data-quick-add-sheet] textarea')?.value).toBe(title)
    expect(await db.tasks.count()).toBe(0)
    await click(document.querySelector('[data-sheet-send]')!)
    await waitFor(() => messages.includes('close:added'), 'Android dismisses the saved sheet')
    expect(messages.filter((message) => message === 'close:added')).toHaveLength(1)
    expect((await db.tasks.toArray()).map((task) => [task.title, task.project_id])).toEqual([[title, project]])
  } finally { await view.unmount() }
})

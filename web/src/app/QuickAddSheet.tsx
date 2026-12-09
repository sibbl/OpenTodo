// Quick add as a bottom sheet (OpenSpec change ux-overhaul, app-shell "Phone
// navigation", "Add from anywhere"): opened by the floating add button, its field
// focused with the keyboard up, the view's defaults applied (Today's date in Today,
// tomorrow in Upcoming, the project in a project), the list visible above it. Under the
// line, the understood fields as chips and a tool row with send (palette-quick-add D7).
// It stays open after an add, the field empty and focused for the next task, until
// the user closes it (quick-add-keep-adding D1).
import { Icon, Popover } from '../ui'
import type { RefObject } from 'react'
import { useLabels, useProjects, useWorkspaceState } from '../lib/localData'
import { addDaysISO, logicalToday } from '../lib/dates'
import { createTaskThenSuggest } from '../lib/assistantSuggest'
import { preferredPlacement } from '../lib/userPrefs'
import { taskDefaults } from './listActions'
import { addTasksUndoable } from '../lib/pasteTasks'
import { showBulkToast } from './bulk/toastStore'
import { QuickAdd, type QuickAddInput } from './QuickAdd'
import type { Route } from './router'
import { t } from '../lib/i18n'
import { switchTo } from '../lib/workspaces'
import { takeQuickAddPreset, type QuickAddPreset } from '../lib/shellActions'
import { createRef, useEffect, useMemo, useState } from 'react'
import { addManyToList, addToList } from './reuseAdd'
import { isReusable } from '../lib/reusable'

// An empty view's "Add a task" on a touch device opens this sheet (lean-chrome D7,
// task-list-presentation "Empty views"): the Shell registers the opener; without a
// Shell (a list rendered alone) the caller focuses its own quick add instead.
let opener: (() => void) | null = null

/** The Shell's way to open the sheet; returns the unregister function. */
export function onQuickAddSheetRequest(fn: () => void): () => void {
  opener = fn
  return () => { if (opener === fn) opener = null }
}

/** Opens the quick-add sheet; false when no Shell is mounted to open it. */
export function requestQuickAddSheet(): boolean {
  if (!opener) return false
  opener()
  return true
}

/** Whether a preset carries explicit capture defaults beyond plain text (android-quick-add-presets D4). */
function hasPresetDefaults(preset: QuickAddPreset | null): boolean {
  return !!preset && !!(preset.workspace || preset.project || preset.labels?.length || preset.priority || preset.due)
}

/** Resolves a preset's due token (`today`, `tomorrow`, or `YYYY-MM-DD`) against `today`. */
function resolvePresetDue(due: string | undefined, today: string): { date: string } | null {
  if (!due) return null
  if (due === 'today') return { date: today }
  if (due === 'tomorrow') return { date: addDaysISO(today, 1) }
  return /^\d{4}-\d{2}-\d{2}$/.test(due) ? { date: due } : null
}

export function QuickAddSheet({ open, onClose, anchor, route, userId }: {
  open: boolean
  onClose: () => void
  anchor: RefObject<HTMLButtonElement | null>
  route: Route
  userId?: string
}) {
  // Live projects, archived included, as in the views' quick add: the parser and the
  // pickers leave archived ones out themselves (web-layering, one visibility rule).
  // Text and preset defaults from a native shell's quick-add widget or shortcut, read once (native-shells D6, android-quick-add-presets D4).
  const initialPreset = useMemo(() => (open ? takeQuickAddPreset() : null), [open])
  const [preset, setPreset] = useState<QuickAddPreset | null>(initialPreset)
  useEffect(() => { setPreset(initialPreset) }, [initialPreset])
  const prefill = initialPreset?.text ?? null
  const projects = useProjects()
  const labels = useLabels()
  const workspaces = useWorkspaceState()
  const activePreset = hasPresetDefaults(preset) ? preset : null
  const presetProject = activePreset?.project ? projects.find((p) => p.id === activePreset.project && !p.archived) ?? null : null
  const presetLabels = activePreset?.labels?.map((id) => labels.find((l) => l.id === id)).filter((l): l is (typeof labels)[number] => !!l) ?? []
  const presetWorkspace = activePreset?.workspace && workspaces.list.length > 1 ? workspaces.list.find((w) => w.id === activePreset.workspace) ?? null : null
  // The same defaults as the view's own quick add line, or the explicit preset's when opened from one; attributes typed in the line override them.
  const withDefaults = ({ labels: typed, ...rest }: QuickAddInput) => {
    const today = logicalToday()
    if (activePreset) {
      const presetDue = resolvePresetDue(activePreset.due, today)
      const base: Record<string, unknown> = {
        project_id: presetProject ? presetProject.id : null,
        due: presetDue,
        ...(activePreset.priority ? { priority: activePreset.priority } : {}),
      }
      return {
        ...base,
        ...rest,
        labels: [...new Set([...presetLabels.map((l) => l.id), ...(typed ?? [])])],
      }
    }
    const { labels: viewLabels, ...defaults } = taskDefaults(route, today, userId)
    if (rest.due || rest.deadline) delete defaults.start
    return { ...defaults, ...rest, labels: [...new Set([...viewLabels, ...(typed ?? [])])] }
  }
  // In a reusable list, its ticked items are suggested while typing, as in the list's own line (reusable-suggest-sheet).
  const listId = activePreset ? (presetProject?.id ?? null) : (route.view === 'project' ? route.id : null)
  const reuseProjectId = listId && isReusable(projects.find((p) => p.id === listId)) ? listId : null
  // A count of adds, so the status line announces "Added" again for each one.
  const [added, setAdded] = useState(0)
  // Each opening owns its acknowledgement, including time spent parsing a draft before onAdd runs.
  const sheet = useMemo(() => open ? createRef<HTMLDivElement>() : null, [open])
  const onAdd = async (input: QuickAddInput) => {
    // Top or bottom of the list it lands in (add-position D3).
    await addToList({ ...withDefaults(input), placement: await preferredPlacement() }, createTaskThenSuggest)
    sheet?.current?.dispatchEvent(new Event('opentodo:quick-add-saved', { bubbles: true }))
    if (sheet?.current) setAdded((n) => n + 1)
  }
  // A pasted list (paste-to-tasks D3): one batch with the view's defaults per line, one Undo.
  const onAddMany = async (inputs: QuickAddInput[]) => {
    const placement = await preferredPlacement()
    await addManyToList(inputs.map(withDefaults), async (fresh) => {
      const added = await addTasksUndoable(fresh, { placement })
      showBulkToast(added.label, added.undoId)
    })
    sheet?.current?.dispatchEvent(new Event('opentodo:quick-add-saved', { bubbles: true }))
  }
  const presetDueText = activePreset?.due === 'today' ? t('Today') : activePreset?.due === 'tomorrow' ? t('Tomorrow') : activePreset?.due
  const showPresetBar = !!(presetWorkspace || presetProject || presetLabels.length || activePreset?.priority || presetDueText)
  return (
    <Popover open={open} onClose={onClose} anchor={anchor} label={t('Add a task')} side="top" align="end" width="sm:w-96" className="pt-3 pb-0">
      <div ref={sheet} data-quick-add-sheet>
        <span className="sr-only" role="status" aria-live="polite" data-sheet-added>{added > 0 && <span key={added}>{t('Added')}</span>}</span>
        {showPresetBar && (
          <div data-quick-add-presets className="flex flex-wrap items-center gap-1.5 px-4 pb-2 text-meta">
            {presetWorkspace && (
              <select aria-label={t('Workspace')} value={presetWorkspace.id}
                className="rounded-full bg-surface-muted px-2 py-0.5 text-muted"
                onChange={async (event) => {
                  const workspace = event.target.value
                  await switchTo(workspace)
                  setPreset((p) => p && { ...p, workspace, project: undefined, labels: undefined })
                }}>
                {workspaces.list.map((w) => <option key={w.id} value={w.id}>{w.name}</option>)}
              </select>
            )}
            {presetProject && (
              <span className="inline-flex items-center gap-1 rounded-full bg-surface-muted px-2 py-0.5 text-ink">
                #{presetProject.name}
                <button type="button" aria-label={t('Remove')} onClick={() => setPreset((p) => (p ? { ...p, project: undefined } : p))} className="text-muted hover:text-ink">
                  <Icon name="x" size="xs" />
                </button>
              </span>
            )}
            {presetLabels.map((lbl) => (
              <span key={lbl.id} className="inline-flex items-center gap-1 rounded-full bg-surface-muted px-2 py-0.5 text-ink">
                @{lbl.name}
                <button type="button" aria-label={t('Remove')} onClick={() => setPreset((p) => (p ? { ...p, labels: p.labels?.filter((id) => id !== lbl.id) } : p))} className="text-muted hover:text-ink">
                  <Icon name="x" size="xs" />
                </button>
              </span>
            ))}
            {activePreset?.priority && (
              <span className="inline-flex items-center gap-1 rounded-full bg-surface-muted px-2 py-0.5 text-ink">
                P{activePreset.priority}
                <button type="button" aria-label={t('Remove')} onClick={() => setPreset((p) => (p ? { ...p, priority: undefined } : p))} className="text-muted hover:text-ink">
                  <Icon name="x" size="xs" />
                </button>
              </span>
            )}
            {presetDueText && (
              <span className="inline-flex items-center gap-1 rounded-full bg-surface-muted px-2 py-0.5 text-ink">
                {presetDueText}
                <button type="button" aria-label={t('Remove')} onClick={() => setPreset((p) => (p ? { ...p, due: undefined } : p))} className="text-muted hover:text-ink">
                  <Icon name="x" size="xs" />
                </button>
              </span>
            )}
          </div>
        )}
        <QuickAdd layout="sheet" autoFocus hideHint initialValue={prefill ?? undefined} placeholder={t('Add a task…')} label={t('Add a task')} reuseProjectId={reuseProjectId} projectId={listId} projects={projects} labels={labels} onAdd={onAdd} onAddMany={onAddMany} />
      </div>
    </Popover>
  )
}

import { useEffect, useSyncExternalStore } from 'react'
import { runView } from '../lib/views'
import { encryptionSnapshot, onEncryptionChange } from '../lib/e2ee'
import { localDueOf } from '../lib/dates'
import { useViewData } from './useViews'

/** Publishes the same filtered, sorted task list that supplies the saved-view screen. */
export default function PinnedViewPublisher() {
  const { views, ctx, projects } = useViewData()
  const encryption = useSyncExternalStore(onEncryptionChange, encryptionSnapshot)
  useEffect(() => {
    const visible = encryption.enabled && !encryption.unlocked ? [] : views.filter((v) => v.kind !== 'dashboard').slice(0, 30)
    const names = new Map(projects.map((p) => [p.id, p.name]))
    const rows = visible.map((v) => {
      const result = runView(v, ctx)
      if (!result.ok) return { id: v.id, name: v.name, count: 0, rows: [] }
      const seen = new Set<string>()
      const tasks = result.groups.flatMap((group) => group.tasks).filter((task) => {
        if (task.completed_at || seen.has(task.id)) return false
        seen.add(task.id)
        return true
      })
      return {
        id: v.id, name: v.name, count: tasks.length,
        rows: tasks.slice(0, 25).map((t) => {
          const due = localDueOf(t.due)
          return { id: t.id, title: t.title, priority: t.priority, date: due?.date, due: due?.date, time: due?.time,
            overdue: !!due && due.date < ctx.today, project: t.project_id && names.get(t.project_id) }
        }),
      }
    })
    const publish = () => document.dispatchEvent(new CustomEvent('opentodo-pinned-views', { detail: rows }))
    publish()
    document.addEventListener('opentodo-pinned-refresh', publish)
    return () => document.removeEventListener('opentodo-pinned-refresh', publish)
  }, [views, ctx, projects, encryption])
  return null
}

import type { Meta, StoryObj } from '@storybook/react-vite'
import type { ReactNode } from 'react'
import { Icon } from '../ui'

const meta: Meta = { title: 'Proposals/wear-task-time', tags: ['no-visual', '!autodocs'] }
export default meta

function Dial({ children }: { children: ReactNode }) {
  return <div className="flex size-64 flex-col items-center justify-center gap-1.5 overflow-hidden rounded-full bg-surface text-default ring-4 ring-default">{children}</div>
}

function Face({ separate }: { separate: boolean }) {
  return <div className="flex flex-wrap justify-center gap-8 p-5">
    <Dial>
      <strong className="mb-1">Pick up coffee</strong>
      {(separate ? [['Date', 'Today'], ['Time', '12:00']] : [['When', 'Today · 12:00'], ['Priority', 'None']]).map(([k, v]) =>
        <div key={k} className="flex w-52 items-center justify-between rounded-full bg-sunken px-4 py-3"><span>{k}</span><b className="text-accent">{v}</b></div>)}
      <div className="mt-1 rounded-full bg-accent px-10 py-2 font-semibold text-on-accent">Save</div>
    </Dial>
    <Dial>
      <strong>{separate ? 'Time' : 'Today'}</strong>
      <div className="grid grid-cols-2 gap-1.5">{['09:00', '12:00', '17:00', '20:00'].map(t =>
        <div key={t} className={'rounded-full px-5 py-2.5 text-center font-semibold ' + (t === '12:00' ? 'bg-accent text-on-accent' : 'bg-sunken')}>{t}</div>)}</div>
      <span className="inline-flex items-center gap-1.5 py-1 text-accent"><Icon name="clock" />Custom time</span>
      <span className="text-meta text-muted">No time</span>
    </Dial>
    <Dial>
      <span className="font-semibold">Minute</span>
      <div className="flex items-center gap-2 text-3xl font-semibold tabular-nums"><span>14</span><span>:</span><div className="flex flex-col items-center"><span className="text-muted">34</span><span className="rounded-control bg-selected p-2 text-accent">35</span><span className="text-muted">36</span></div></div>
      <span className="rounded-full bg-accent px-6 py-2 text-on-accent"><Icon name="check" /></span>
    </Dial>
  </div>
}
export const Separate: StoryObj = { name: 'A: Date and Time rows', render: () => <Face separate /> }
export const When: StoryObj = { name: 'B: When row', render: () => <Face separate={false} /> }

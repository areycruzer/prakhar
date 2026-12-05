import { createContext, useContext, useState } from 'react'
import type { ReactNode } from 'react'

type Session = { id: string; name: string }
export const example = { id: 'example', name: 'Example session' }
export const SessionContext = createContext({ sportId: '', session: example })
export type Metric = {
  label: string
  value: string
  count: number
  total: number
  pending: number
  achieved: boolean | null
}
export type SportSummary = Metric & { example: boolean; session: string; updatedAt: string }

export function fraction(label: string, count: number, total: number, pending = 0, goal?: number): Metric {
  return { label, count, total, pending, value: total ? count + '/' + total : '—',
    achieved: goal === undefined || pending || !total ? null : count >= goal }
}

type Change = { note: string; at: string }
type RecordData<T> = { data: T; history: Change[] }
function readRecord<T>(key: string, fallback: T, valid: (data: T) => boolean) {
  const empty: RecordData<T> = { data: fallback, history: [] }
  try {
    const raw = localStorage.getItem(key)
    if (raw === null) return { record: empty, issue: '' }
    const record: RecordData<T> = JSON.parse(raw)
    if (Array.isArray(record.history) && record.history.every(c => typeof c.note === 'string' && typeof c.at === 'string') && valid(record.data)) {
      return { record, issue: '' }
    }
    throw new Error()
  } catch {
    return { record: empty, issue: 'Saved data is unavailable. Changes here will only last until you leave this session.' }
  }
}

type Merge<T> = (base: T, proposed: T, saved: T) => T | null

// Serialize read/check/write across tabs where Web Locks is available. Older
// browsers still reject a stale snapshot when the competing write has landed.
export function withRecordLock(key: string, write: () => void, failed: () => void) {
  if (!navigator.locks) { write(); return }
  // A reload can otherwise cancel a write while a second tab holds the lock.
  function warn(event: BeforeUnloadEvent) { event.preventDefault() }
  window.addEventListener('beforeunload', warn)
  void navigator.locks.request(key, write).catch(failed).finally(() => {
    window.removeEventListener('beforeunload', warn)
  })
}

export function useSportRecord<T>(sample: T, blank: T, valid: (data: T) => boolean, measure: (data: T) => Metric, merge?: Merge<T>) {
  const { sportId, session } = useContext(SessionContext)
  const isExample = session.id === example.id
  const key = 'prakhar:sport:v1:' + sportId + ':' + session.id
  const [loaded] = useState(() => readRecord(key, isExample ? sample : blank, valid))
  const [record, setRecord] = useState(loaded.record)
  const [issue, setIssue] = useState(loaded.issue)

  const [conflict, setConflict] = useState(false)
  const [pending, setPending] = useState(0)

  function save(data: T, note: string) {
    if (!valid(data)) throw new Error('Invalid sport record')
    const at = new Date().toISOString()
    const change = { at, note }
    const local = { data, history: [change, ...record.history] }
    // Apply the draft now so keyed editors reset before a second input arrives.
    // Never announce a successful save until all queued writes have completed.
    setRecord(local)
    if (loaded.issue || conflict) return
    function failed() {
      setPending(n => n - 1)
      setIssue('This change is in memory only. Local storage is unavailable or full.')
    }
    setPending(n => n + 1)
    withRecordLock(key, () => {
      const { record: saved, issue: unreadable } = readRecord(key, isExample ? sample : blank, valid)
      const unchanged = JSON.stringify(saved) === JSON.stringify(record)
      const prior = saved.history.slice(saved.history.length - record.history.length)
      const canMerge = saved.history.length > record.history.length && JSON.stringify(prior) === JSON.stringify(record.history)
      const value = unchanged ? data : canMerge ? merge?.(record.data, data, saved.data) : null
      if (unreadable || value == null || !valid(value)) {
        setPending(n => n - 1)
        setConflict(true)
        setIssue('This session changed elsewhere or is unreadable. Your edits are in memory only. Copy your review notes before loading the saved version.')
        return
      }
      const next = { data: value, history: [change, ...saved.history] }
      try {
        localStorage.setItem(key, JSON.stringify(next))
      } catch { failed(); return }
      setPending(n => n - 1)
      if (!unchanged) setRecord(draft => draft === local ? next : draft)
      const summary: SportSummary = { ...measure(value), updatedAt: at, example: isExample, session: session.name }
      try {
        localStorage.setItem('prakhar:sport-summary:' + sportId, JSON.stringify(summary))
        window.dispatchEvent(new CustomEvent('prakhar:sport-update', { detail: { sportId, summary } }))
        setIssue('')
      } catch {
        setIssue('The record was saved. The dashboard summary could not be updated.')
      }
    }, failed)
  }

  const history = <div className="sp-log">
    {issue && <p role="alert" className="sp-error">{issue}</p>}
    {conflict && <button className="sp-secondary" type="button" onClick={() => window.location.reload()}>Discard local edits and load saved version</button>}
    <details>
      <summary>Review history · {record.history.length} {record.history.length === 1 ? 'change' : 'changes'}</summary>
      <p>{isExample ? 'Synthetic practice data. Changes affect this example on this device.' : 'Local observations entered on this device.'}</p>
      {record.history.map((c, i) => <div className="sp-entry" key={c.at + i}><time dateTime={c.at}>{new Date(c.at).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' })}</time><span>{c.note}</span></div>)}
    </details>
    <span role="status">{pending ? 'Saving…' : !issue && record.history.length > 0 ? 'Saved on this device' : ''}</span>
  </div>
  return { data: record.data, save, history, isExample }
}

export function Heading({ title, sub, children }: { title: string; sub: string; children?: ReactNode }) {
  return <div className="sp-heading"><div><h2>{title}</h2><p>{sub}</p></div>{children}</div>
}
export function Metrics({ rows }: { rows: [string, ReactNode, string][] }) {
  return <dl className="sp-metrics" aria-live="polite">{rows.map(([name, value, sub]) => <div key={name}>
    <dt>{name}</dt><dd>{value}</dd><dd>{sub}</dd>
  </div>)}</dl>
}
export function Choice({ options, value, onChange, label }: { options: string[]; value: number; onChange: (index: number) => void; label: string }) {
  return <div className="sp-tabs" role="group" aria-label={label}>{options.map((v, i) => <button type="button" key={v} aria-pressed={value === i} onClick={() => onChange(i)}>{v}</button>)}</div>
}
export function Numbers({ labels, selected, states, onPick, noun }: {
  labels: string[]; selected: number; states: (boolean | null)[]; onPick: (index: number) => void; noun: string
}) {
  return <div role="group" aria-label={noun + ' selector'} className="sp-numbers">{labels.map((v, i) =>
    <button key={i} type="button" aria-label={noun + ' ' + (i + 1) + ' · ' + v} aria-pressed={i === selected}
      data-state={states[i] === null ? 'pending' : states[i] ? 'yes' : 'no'} onClick={() => onPick(i)}>{i + 1}<small>{v}</small></button>)}</div>
}
export function replaceAt<T>(list: T[], index: number, value: T): T[] {
  return list.map((x, i) => i === index ? value : x)
}
export const timeLabel = (value: number | null) => value === null ? '—' : value.toFixed(2) + ' s'
export const real = (value: unknown, low = 0, high = 3600) => typeof value === 'number' && Number.isFinite(value) && value >= low && value <= high
export type { Session }

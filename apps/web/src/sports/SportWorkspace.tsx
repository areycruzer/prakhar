import { useState } from 'react'
import { catalog } from './catalog'
import { example, SessionContext, withRecordLock } from './records'
import type { Session } from './records'
import Athletics from './Athletics'
import Badminton from './Badminton'
import Cricket from './Cricket'
import Football from './Football'
import SportLedger from './SportLedger'
import './sports.css'

function SportSession({ sportId }: { sportId: string }) {
  const storageKey = 'prakhar:sport-sessions:v1:' + sportId
  const initial = { selected: example.id, sessions: [example] }
  function readSessions() {
    const raw = localStorage.getItem(storageKey)
    if (raw === null) return initial
    const parsed: { selected: string; sessions: Session[] } = JSON.parse(raw)
    if (!parsed.sessions.every(s => typeof s.id === 'string' && typeof s.name === 'string') ||
        !parsed.sessions.some(s => s.id === parsed.selected)) throw Error('Invalid saved sessions')
    return parsed
  }
  const [book, setBook] = useState(() => {
    try { return readSessions() } catch { return initial }
  })
  const [creating, setCreating] = useState(false)
  const [error, setError] = useState('')
  const session = book.sessions.find(s => s.id === book.selected) ?? example
  const sport = catalog.find(s => s.id === sportId)
  if (!sport) return <p>Choose a sport to open its session log.</p>
  function select(selected: string, addition?: Session) {
    const failed = () => setError('Session list could not be saved on this device.')
    withRecordLock(storageKey, () => {
      try {
        const sessions = [...readSessions().sessions]
        if (addition) {
          if (sessions.some(s => s.id === addition.id || s.name.toLowerCase() === addition.name.toLowerCase())) {
            setError('Enter a unique session name.')
            return
          }
          sessions.push(addition)
        }
        if (!sessions.some(s => s.id === selected)) { failed(); return }
        const next = { selected, sessions }
        localStorage.setItem(storageKey, JSON.stringify(next))
        setBook(next)
        setCreating(false)
        setError('')
      } catch { failed() }
    }, failed)
  }
  return <section className="sp-work" aria-label={sport.name + ' training workspace'}>
    <div className="sp-toolbar">
      <div className="sp-inline">
        <h1>{sport.name}</h1><span className="sp-kicker">{session.id === example.id ? 'Synthetic example' : 'Manual record'}</span>
        <select aria-label="Choose saved session" value={session.id} onChange={event => select(event.target.value)}>
          {book.sessions.map(s => <option key={s.id} value={s.id}>{s.name}</option>)}
        </select>
      </div>
      <button type="button" className="sp-secondary" onClick={() => { setCreating(!creating); setError('') }}>{creating ? 'Cancel' : '+ New session'}</button>
    </div>
    {creating && <form className="sp-create" onSubmit={event => {
      event.preventDefault()
      const name = String(new FormData(event.currentTarget).get('name') || '').trim()
      if (!name || book.sessions.some(s => s.name.toLowerCase() === name.toLowerCase())) { setError('Enter a unique session name.'); return }
      const id = globalThis.crypto?.randomUUID?.() ?? Date.now().toString(36) + Math.random().toString(36).slice(2)
      select(id, { id, name })
    }}>
      <label>Session name<input name="name" required maxLength={56} placeholder="Squad or athlete · date" /></label>
      <button type="submit" className="sp-primary">Create empty log</button>
    </form>}
    {error && <p className="sp-error" role="alert">{error}</p>}
    <SessionContext.Provider key={session.id} value={{ sportId, session }}>
      {sportId === 'athletics' ? <Athletics /> : sportId === 'badminton' ? <Badminton /> : sportId === 'cricket' ? <Cricket /> : sportId === 'football' ? <Football /> : <SportLedger sportId={sportId} />}
    </SessionContext.Provider>
  </section>
}
export default function SportWorkspace({ sportId }: { sportId: string }) {
  return <SportSession key={sportId} sportId={sportId} />
}

import { useState } from 'react'
import { Heading, Metrics, Numbers, fraction, real, replaceAt, useSportRecord } from './records'

type Call = 'Inside' | 'Outside' | 'Unresolved'
type Position = [number, number]
export type Ball = { point: Position | null; call: Call; flagged: boolean }
const points: Position[] = [[35, 32], [46, 32], [72, 17], [59, 32], [35, 51], [23, 57], [48, 51], [65, 51], [57, 68], [40, 68], [77, 73], [20, 24]]
export const inside = ([x, y]: Position) => x >= 30 && x <= 65 && y >= 23 && y <= 77
const sample: Ball[] = points.map(point => ({ point, call: inside(point) ? 'Inside' : 'Outside', flagged: false }))
const blank: Ball[] = points.map(() => ({ point: null, call: 'Unresolved', flagged: false }))
const valid = (balls: Ball[]) => balls.length === 12 && balls.every(b =>
  ['Inside','Outside','Unresolved'].includes(b.call) && typeof b.flagged === 'boolean' &&
  (b.point === null || b.point.length === 2 && b.point.every(n => real(n, 0, 100))))
export function targetScore(balls: Ball[]) {
  const pending = balls.filter(b => b.call === 'Unresolved').length
  return fraction('Target-zone deliveries', balls.filter(b => b.call === 'Inside').length, balls.length - pending, pending, 8)
}
// Each delivery has a stable slot. Merge independent reviews only. A different
// call on the same slot requires a reviewer, even if both scores would match.
function mergeDeliveries(base: Ball[], proposed: Ball[], saved: Ball[]) {
  const next = [...saved]
  for (const [i, ball] of proposed.entries()) {
    if (JSON.stringify(ball) === JSON.stringify(base[i])) continue
    if (JSON.stringify(saved[i]) !== JSON.stringify(base[i])) return null
    next[i] = ball
  }
  return next
}
const position = (p: Position | null) => p ? p.join(', ') + '%' : 'No map mark'
const status = (b: Ball) => b.call + (b.flagged ? ' · flagged' : '')
export default function Cricket() {
  const { data, save, history, isExample } = useSportRecord(sample, blank, valid, targetScore, mergeDeliveries)
  const [selected, setSelected] = useState(isExample ? 7 : 0)
  const [draft, setDraft] = useState<Position | null>(null)
  const ball = data[selected]
  const pick = (i: number) => { setSelected(i); setDraft(null) }
  const metric = targetScore(data)
  const flagged = data.filter(b => b.flagged).length
  function commit(next: Ball) {
    save(replaceAt(data, selected, next), 'Delivery ' + (selected + 1) + ' · ' + status(ball) + ' (' + position(ball.point) + ') → ' + status(next) + ' (' + position(next.point) + ')')
    setDraft(null)
  }
  const display = draft ?? ball.point
  return <>
    <Heading title={(isExample ? 'Kabir · ' : '') + 'Target-zone accuracy'} sub="12 deliveries · First ground contact · Target boundary included" />
    <Metrics rows={[['Inside target', metric.value, metric.pending + ' unresolved of 12'], ['Flagged', String(flagged), 'Kept in current score'],
      ['Goal', '8 hits', metric.achieved === null ? 'Set incomplete' : metric.achieved ? 'Goal met' : 'Goal open']]} />
    <div className="sp-grid">
      <div className="sp-panel">
        <div className="sp-between"><h3>First-bounce map</h3><small>Plan view · schematic</small></div>
        <div className="sp-court sp-pitch">
          <button className="sp-plot" type="button" aria-label="Place first bounce on map" onClick={e => {
            const r = e.currentTarget.getBoundingClientRect()
            setDraft(e.detail === 0 ? [50, 50] : [Math.round(100*(e.clientX-r.left)/r.width), Math.round(100*(e.clientY-r.top)/r.height)])
          }}>
            <svg viewBox="0 0 500 300" aria-hidden="true">
              <path className="sp-lines" d="M48 32V268 M452 32V268 M15 83H65 M15 217H65 M435 83H485 M435 217H485"/>
              <rect x="150" y="69" width="175" height="162" stroke="#dafb89" strokeWidth="2" fill="#dafb8929" strokeDasharray="7 4"/>
              <text x="237" y="56" textAnchor="middle" fill="#f3ffd8" fontSize="13" letterSpacing="2">TARGET</text>
            </svg>
          </button>
          {data.map((b, i) => b.point && <button type="button" className="sp-dot" key={i} style={{left: b.point[0]+'%', top: b.point[1]+'%'}}
            aria-pressed={selected === i} aria-label={'Select delivery ' + (i+1) + ' · ' + status(b)}
            data-state={b.call === 'Inside' ? 'yes' : b.call === 'Outside' ? 'no' : 'pending'} onClick={() => pick(i)}>{i+1}</button>)}
          {draft && <span className="sp-draft" style={{left: draft[0]+'%',top: draft[1]+'%'}}>+</span>}
        </div>
        <Numbers noun="Delivery" selected={selected} onPick={pick} labels={data.map(b => b.flagged ? 'Flag' : b.call === 'Unresolved' ? 'Open' : b.call === 'Inside' ? 'In' : 'Out')}
          states={data.map(b => b.call === 'Unresolved' ? null : b.call === 'Inside')} />
      </div>
      <div className="sp-panel">
        <div className="sp-between"><h3>Delivery {selected+1}</h3><strong className="sp-tag">{status(ball)}</strong></div>
        <p className="sp-hint">Select a delivery, then tap the map to place or move its first bounce. A reviewer can override the map call.</p>
        <div className="sp-note">{display ? <>{draft ? 'Proposed' : 'Recorded'} position · {position(display)}<br />Map reading · {inside(display) ? 'Inside' : 'Outside'} target</> : 'No landing mark. Record a witnessed call or leave it unresolved.'}</div>
        <div className="sp-form">
          <button className="sp-primary" disabled={!draft && !ball.flagged && ball.call === 'Outside'} onClick={() => commit({point:display, call:'Outside',flagged:false})}>Confirm outside</button>
          <button className="sp-secondary" disabled={!draft && !ball.flagged && ball.call === 'Inside'} onClick={() => commit({point:display, call:'Inside',flagged:false})}>Confirm inside</button>
          <div className="sp-inline">
            <button className="sp-secondary" disabled={!!draft} onClick={() => commit({...ball, flagged:!ball.flagged})}>{ball.flagged ? 'Remove flag' : 'Flag'}</button>
            {draft ? <button type="button" onClick={() => setDraft(null)}>Cancel move</button> : <button disabled={ball.call === 'Unresolved'} onClick={() => commit({...ball,call:'Unresolved',flagged:false})}>Mark unresolved</button>}
          </div>
        </div>
        <p className="sp-hint">Flags leave the existing call in place. Unresolved deliveries stay in the set and await a decision.</p>
      </div>
    </div>{history}
  </>
}

import { useState } from 'react'
import { Choice, Heading, Metrics, Numbers, fraction, real, replaceAt, useSportRecord } from './records'

const outcomes = ['Unreviewed', 'Controlled', 'Turnover', 'Incomplete pass'] as const
export type Play = {
  passer: string; receiver: string; outcome: typeof outcomes[number]; same: boolean
  start: number; end: number; lane: number
}
const blankPlay: Play = { passer: '', receiver: '', outcome: 'Unreviewed', same: true, start: 24, end: 75, lane: 33 }
const players = ['Aman', 'Zaid', 'Ravi', 'Dev']
const examples: Play[] = Array.from({ length: 10 }, (_, i) => ({
  passer: players[i % 4], receiver: players[(i + 1) % 4], outcome: i === 2 ? 'Turnover' : i === 8 ? 'Incomplete pass' : 'Controlled',
  start: 17 + i % 4 * 4, end: i === 5 ? 49 : 69 + (i * 7) % 21, lane: 19 + i * 19 % 65, same: true,
}))
const sample = { plays: examples, previous: 4 as number | null }
const blank = { plays: examples.map(() => blankPlay), previous: null as number | null }
const valid = (set: typeof sample) => (set.previous === null || Number.isInteger(set.previous) && real(set.previous, 0, 10)) &&
  set.plays.length === 10 && set.plays.every(p => typeof p.passer === 'string' && typeof p.receiver === 'string' && typeof p.same === 'boolean' && outcomes.includes(p.outcome) &&
    real(p.start, 5, 55) && real(p.end, 5, 95) && real(p.lane, 5, 95))
export function escaped(p: Play) {
  if (p.outcome === 'Unreviewed' || !p.passer.trim() || (p.outcome === 'Controlled' && !p.receiver.trim())) return null
  return p.same && p.outcome === 'Controlled' && p.end > 55 && p.end > p.start
}
function score(set: typeof sample) {
  const decisions = set.plays.map(escaped)
  const pending = decisions.filter(x => x === null).length
  return fraction('Press escapes', decisions.filter(Boolean).length, 10 - pending, pending)
}
const describe = (p: Play) => (p.passer || '?') + ' → ' + (p.receiver || '?') + ' · ' + p.outcome + ' · ' + p.start + '% to ' + p.end + '% · ' + (p.same ? 'same possession' : 'possession changed')
export default function Football() {
  const { data, save, history, isExample } = useSportRecord(sample, blank, valid, score)
  const [selected, setSelected] = useState(isExample ? 2 : 0)
  const [draft, setDraft] = useState<Play | null>(null)
  const [step, setStep] = useState(2)
  const play = draft ?? data.plays[selected]
  const pick = (i: number) => { setSelected(i); setDraft(null); setStep(2) }
  const patch = (change: Partial<Play>) => setDraft({ ...play, ...change })
  const metric = score(data)
  const status = escaped(play)
  const fromY = play.lane < 50 ? 71 : 29
  const duplicate = !!play.passer.trim() && play.passer.trim().toLowerCase() === play.receiver.trim().toLowerCase()
  return <>
    <Heading title={(isExample ? 'Blue unit · ' : '') + 'Playing through a press'} sub="Defensive third · High press · Forward play from left to right" />
    <Metrics rows={[['Escaped pressure', metric.value, metric.pending + ' pending review'], ['Previous set', data.previous === null ? '—' : data.previous + '/10', 'Same unit and start area'], ['Failed exits', String(metric.total - metric.count), 'Resolved possessions']]} />
    <div className="sp-grid">
      <div className="sp-panel">
        <div className="sp-between"><h3>Unit tactics</h3><small>Pressure line at 55%</small></div>
        <div className="sp-court sp-football">
          <svg viewBox="0 0 500 310" role="img" aria-label={describe(play)}>
            <path className="sp-lines" d="M12 12H488V298H12Z M12 77H87V233H12 M488 77H413V233H488 M250 12V298"/>
            <circle className="sp-lines" cx="250" cy="155" r="54"/>
            <path stroke="#fcda87" strokeDasharray="5 6" strokeWidth="3" d="M275 14V296"/>
            {[[45,27],[46,72],[65,55]].map(([x,y]) => <circle key={x} cx={x*5} cy={y*3.1} r="9" fill="#ff9579" stroke="#772c19" strokeWidth="2" />)}
            {step > 0 && <line x1={play.start*5} y1={fromY*3.1} x2={play.end*5} y2={play.lane*3.1} className="sp-route" />}
            {[[play.start,fromY,play.passer || 'Passer'],[play.end,play.lane,play.receiver || 'Unknown']].map(([x,y,name],i) =>
              <g key={i} transform={'translate('+Number(x)*5+','+Number(y)*3.1+')'}>
                <circle r="12" fill={step === 2 && i === 1 ? '#d5fc84' : '#fff'} stroke="#22394f" strokeWidth="3"/>
                <text textAnchor="middle" fill="white" fontWeight="700" y={Number(y) < 14 ? 32 : -20} fontSize="14">{String(name).slice(0, 10)}</text>
              </g>)}
            <circle cx={step === 0 ? play.start*5+13 : step === 1 ? (play.start+play.end)*2.5 : play.end*5-13} cy={step === 0 ? fromY*3.1 : step === 1 ? (fromY+play.lane)*1.55 : play.lane*3.1} r="6" stroke="#132923" strokeWidth="2" fill="#fff"/>
          </svg>
        </div>
        <Choice label="Tactical sequence" options={['1 · Pressure', '2 · Pass', '3 · Reception']} value={step} onChange={setStep}/>
        <Numbers noun="Possession" labels={data.plays.map(p => escaped(p) === null ? 'Open' : escaped(p) ? 'Exit' : 'Failed')} states={data.plays.map(escaped)} selected={selected} onPick={pick}/>
        <p className="sp-hint">Schematic sequence · Coral markers represent pressure. The unit earns an exit when a teammate controls a forward pass beyond the line in the same possession.</p>
      </div>
      <div className="sp-panel">
        <h3>Possession {selected+1}</h3>
        <form className="sp-form" onSubmit={e => {
          e.preventDefault()
          if (duplicate || !play.passer.trim()) return
          save({...data, plays:replaceAt(data.plays,selected,play)}, 'Possession ' + (selected+1) + ' · ' + describe(data.plays[selected]) + ' → ' + describe(play))
          setDraft(null)
        }}>
          <div className="sp-fields">
            <label>Passer<input required maxLength={28} value={play.passer} onChange={e => patch({passer:e.target.value})}/></label>
            <label>Receiver<input placeholder="Unknown" maxLength={28} value={play.receiver} onChange={e => patch({receiver:e.target.value})}/></label>
          </div>
          <label>Outcome<select value={play.outcome} onChange={e => patch({outcome:e.target.value as Play['outcome']})}>{outcomes.map(o => <option key={o}>{o}</option>)}</select></label>
          <label>Reception position · {play.end}%<input type="range" min="5" max="95" value={play.end} onChange={e => {patch({end:+e.target.value});setStep(2)}}/></label>
          <label className="sp-check"><input type="checkbox" checked={play.same} onChange={e => patch({same:e.target.checked})}/>Same possession</label>
          <div className="sp-note" role="status">{duplicate ? 'Passer and receiver must differ.' : status === null ? 'Awaiting review or player identity.' : status ? 'Controlled exit beyond the line.' : 'No controlled exit on this possession.'}</div>
          <button className="sp-primary" disabled={!draft || duplicate || !play.passer.trim()}>Save possession</button>
        </form>
      </div>
    </div>
    <details className="sp-plan"><summary>Compare a previous 10-possession set</summary><form className="sp-create" onSubmit={e => {
      e.preventDefault()
      const previous = +String(new FormData(e.currentTarget).get('count'))
      save({...data,previous}, 'Previous matched set · ' + (data.previous ?? '—') + ' → ' + previous + '/10')
    }}><label>Confirmed escapes<input name="count" type="number" min="0" max="10" required defaultValue={data.previous ?? ''}/></label><button className="sp-primary">Save comparison</button></form></details>
    {history}
  </>
}

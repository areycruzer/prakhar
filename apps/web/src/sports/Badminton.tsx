import { useState } from 'react'
import { Choice, Heading, Metrics, Numbers, fraction, real, replaceAt, timeLabel, useSportRecord } from './records'

type Interval = number | null
type Drill = { active: number; visits: Interval[][]; cue: string; retest: string }
const demo: Drill = { active: 1,
  visits: [[1.20, .93, 1.14, .88, .94, 1.07, .93, .97, 1.21, .89],
    [.95, .91, 1.08, .88, .96, .99, .96, .93, 1.10, .83],
    [.91, .86, .97, .83, .96, .92, .91, .91, 1.03, .82]],
  cue: '', retest: '',
}
const blank: Drill = { active: 0, visits: Array.from({ length: 3 }, () => Array(10).fill(null)), cue: '', retest: '' }
const corners = ['Front left', 'Front right', 'Mid left', 'Mid right', 'Rear left', 'Rear right']
const order = [0, 1, 4, 2, 5, 3, 1, 0, 5, 4]
const positions = [[16, 16], [73, 16], [16, 77], [22, 48], [73, 77], [78, 48], [86, 16], [29, 16], [86, 77], [29, 77]]
const names = ['Baseline', 'Current', 'Retest']
const valid = (d: Drill) => [0, 1, 2].includes(d.active) && d.visits.length === 3 && d.visits.every(v => v.length === 10 && v.every(t => t === null || real(t, .01, 60))) && typeof d.cue === 'string' && typeof d.retest === 'string'
export function returns(times: Interval[]) {
  const resolved = times.filter((t): t is number => t !== null)
  return fraction('On-time returns', resolved.filter(t => t <= 1).length, resolved.length, 10 - resolved.length, 8)
}

export default function Badminton() {
  const { data, save, history, isExample } = useSportRecord(demo, blank, valid, d => returns(d.visits[d.active]))
  const [visit, setVisit] = useState(data.active)
  const [feed, setFeed] = useState(isExample ? 2 : 0)
  const times = data.visits[visit]
  const metric = returns(times)
  const comparison = data.visits.map(returns)
  const update = (value: Interval) => {
    const next = replaceAt(data.visits, visit, replaceAt(times, feed, value))
    save({ ...data, active: visit, visits: next }, names[visit] + ' · Feed ' + (feed + 1) + ' · ' + corners[order[feed]] + ' · ' + timeLabel(times[feed]) + ' → ' + (value === null ? 'Awaiting review' : timeLabel(value)))
  }
  const other = order.findIndex((corner, i) => corner === order[feed] && i !== feed && times[i] !== null)
  return <>
    <Heading title={(isExample ? 'Asha · ' : '') + 'Six-corner recovery'} sub="Outer foot contact to first foot inside the marked base · 1.00 s inclusive">
      <Choice options={['Baseline', 'Current', isExample ? 'Day 7 retest' : 'Retest']} label="Drill visit" value={visit} onChange={setVisit} />
    </Heading>
    <Metrics rows={ancillaryMetrics(metric, comparison[0].value)} />
    <div className="sp-grid">
      <div className="sp-panel">
        <div className="sp-between"><h3>Return to base</h3><small>{names[visit]} · 10 feeds</small></div>
        <div className="sp-court sp-badminton">
          <svg viewBox="0 0 500 310" aria-hidden="true">
            <rect x="28" y="21" width="444" height="266" className="sp-lines"/>
            <path d="M53 21V287 M447 21V287 M28 92H472 M250 92V287 M28 251H472" className="sp-lines"/>
            <path d={'M'+ positions[feed][0] * 5 + ' ' + positions[feed][1] * 3.1 + ' L250 155'} className="sp-route"/>
            <circle cx="250" cy="155" r="34" fill="#122d30" stroke="#fff" strokeDasharray="3 4"/>
            <text x="250" y="160" textAnchor="middle" fill="white" fontSize="14">BASE</text>
          </svg>
          {positions.map(([x, y], i) => <button key={i} className="sp-dot" type="button" style={{ left: x+'%', top: y+'%' }}
            aria-label={'Select feed ' + (i+1) + ' · ' + corners[order[i]]} data-state={times[i] === null ? 'pending' : times[i] <= 1 ? 'yes' : 'no'}
            aria-pressed={i === feed} onClick={() => setFeed(i)}>{i+1}</button>)}
        </div>
        <Numbers noun="Feed" labels={times.map(t => t === null ? 'Open' : t <= 1 ? 'On time' : 'Late')} states={times.map(t => t === null ? null : t <= 1)} selected={feed} onPick={setFeed}/>
      </div>
      <div className="sp-panel">
        <h3>Feed {feed + 1} · {corners[order[feed]]}</h3>
        <div className="sp-compare">{data.visits.map((v, i) => <div key={i} data-active={visit === i}><small>{names[i]}</small><b>{timeLabel(v[feed])}</b><span>{comparison[i].value} on time</span></div>)}</div>
        {other > -1 && <button type="button" className="sp-link" onClick={() => setFeed(other)}>Same corner · Feed {other + 1} in {timeLabel(times[other])} →</button>}
        <form className="sp-form" key={visit + '-' + feed + '-' + times[feed]} onSubmit={e => {
          e.preventDefault()
          update(Number(new FormData(e.currentTarget).get('interval')))
        }}>
          <label>Confirmed interval (s)<input name="interval" required type="number" min="0.01" max="60" step="0.01" defaultValue={times[feed] ?? ''}/></label>
          <div className="sp-inline"><button className="sp-primary">Save return</button><button className="sp-secondary" type="button" disabled={times[feed] === null} onClick={() => update(null)}>Mark unclear</button></div>
        </form>
        <p className="sp-hint">If the foot is hidden at the deadline, leave the return open for review.</p>
      </div>
    </div>
    <details className="sp-plan"><summary>{data.retest ? 'Retest scheduled · ' + data.retest : 'Add a coaching cue and retest date'}</summary>
      <form className="sp-form" onSubmit={e => {
        e.preventDefault()
        const form = new FormData(e.currentTarget)
        const cue = String(form.get('cue')).trim()
        const retest = String(form.get('date'))
        if (cue && retest) save({ ...data, cue, retest }, 'Retest · ' + retest + ' · ' + cue)
      }}>
        <div className="sp-fields"><label>Coaching cue<input name="cue" required pattern=".*\S.*" maxLength={140} defaultValue={data.cue}/></label>
        <label>Retest date<input type="date" name="date" required defaultValue={data.retest}/></label></div>
        <button className="sp-primary">Save retest</button>
      </form>
    </details>{history}
  </>
}

function ancillaryMetrics(m: ReturnType<typeof returns>, baseline: string): [string, string, string][] {
  return [['On-time returns', m.value, m.pending + ' pending review'], ['Baseline', baseline, 'Same corner order'],
    ['Session goal', '8/10', m.achieved === null ? 'Awaiting all feeds' : m.achieved ? 'Goal met' : 'Below goal']]
}

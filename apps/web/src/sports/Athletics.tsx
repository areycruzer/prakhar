import { useEffect, useState } from 'react'
import { readTcx } from './tcx'
import { Choice, Heading, Metrics, real, replaceAt, timeLabel, useSportRecord } from './records'

export type Run = { first: number | null; finish: number | null; source: string }
const sources = ['Stopwatch', 'Timing sheet', 'Video review']
const empty: Run = { first: null, finish: null, source: sources[0] }
const example: Run[] = [{ first: 74, finish: 160, source: sources[1] }, { first: 78, finish: 160, source: sources[1] }]
export const gap = (run: Run) => run.first === null || run.finish === null ? null : +Math.abs(run.finish - 2 * run.first).toFixed(2)
const valid = (runs: Run[]) => runs.length === 2 && runs.every(r => (sources.includes(r.source) || r.source === 'TCX import') &&
  (r.finish === null ? r.first === null : real(r.finish, 0.01) && (r.first === null || real(r.first, 0.01) && r.first < r.finish)))
const clock = (v: number | null) => v === null ? '—' : Math.floor(v / 60) + ':' + (v % 60).toFixed(2).padStart(5, '0').replace(/\.00$/, '')
const names = ['Earlier', 'Latest']

function TcxImport({ target, commit }: { target: string; commit: (run: Run) => void }) {
  const [preview, setPreview] = useState<Awaited<ReturnType<typeof readTcx>> | null>(null)
  const [issue, setIssue] = useState('')
  const [loading, setLoading] = useState(false)
  return <details>
    <summary>Import TCX timing file</summary>
    <div className="sp-form">
      <p>One activity with two laps of 395–405 m each. Up to 2 MiB. Only reviewed times are saved.</p>
      <label>TCX file for {target.toLowerCase()} run<input type="file" accept=".tcx" disabled={loading} onChange={async e => {
        const file = e.currentTarget.files?.[0]
        if (!file) return
        e.currentTarget.value = ''
        setPreview(null); setIssue(''); setLoading(true)
        try { setPreview(await readTcx(file)) }
        catch (error) { setIssue(error instanceof Error ? error.message : 'Unable to read the file.') }
        finally { setLoading(false) }
      }}/></label>
      {loading && <p role="status">Reading lap times…</p>}
      {issue && <p role="alert" className="sp-error">{issue}</p>}
      {preview && <>
        <div className="sp-note" role="status">Lap 1 · {preview.distances[0]} m · {timeLabel(preview.first)}<br/>
          Lap 2 · {preview.distances[1]} m · {timeLabel(preview.second)}<br/>
          <strong>Total · {timeLabel(preview.finish)}</strong>
        </div>
        <div className="sp-inline"><button type="button" className="sp-primary" onClick={() => {
          commit({ first:preview.first, finish:preview.finish, source:'TCX import' })
          setPreview(null)
        }}>Import into {target.toLowerCase()} run</button><button type="button" onClick={() => setPreview(null)}>Discard</button></div>
      </>}
    </div>
  </details>
}

function RunEditor({ run, commit, target }: { run: Run; target: string; commit: (run: Run) => void }) {
  const [first, setFirst] = useState(String(run.first ?? ''))
  const [finish, setFinish] = useState(String(run.finish ?? ''))
  const [source, setSource] = useState(run.source === 'TCX import' ? 'Timing sheet' : run.source)
  const [start, setStart] = useState<number | null>(null)
  const [elapsed, setElapsed] = useState(0)
  useEffect(() => {
    if (start === null) return
    const tick = window.setInterval(() => setElapsed((performance.now() - start) / 1000), 60)
    return () => window.clearInterval(tick)
  }, [start])
  const proposed: Run = { first: first ? +first : null, finish: finish ? +finish : null, source }
  const problem = finish && !valid([proposed, empty])
  return <>{start === null && <TcxImport target={target} commit={commit}/>}<form className="sp-form" onSubmit={e => { e.preventDefault(); if (finish && !problem && start === null) commit(proposed) }}>
    <label>Timing source<select value={source} disabled={start !== null} onChange={e => setSource(e.target.value)}>{sources.map(s => <option key={s}>{s}</option>)}</select></label>
    {source === sources[0] && <div className="sp-inline">{start === null ?
      <button className="sp-secondary" type="button" onClick={() => { setFirst(''); setFinish(''); setElapsed(0); setStart(performance.now()) }}>Start clock</button> :
      <><b>{clock(elapsed)}</b><button type="button" className="sp-secondary" onClick={() => {
        const now = ((performance.now() - start) / 1000).toFixed(2)
        if (!first) setFirst(now)
        else { setFinish(now); setStart(null) }
      }}>{first ? 'Finish 800 m' : 'Tap 400 m'}</button>
      <button type="button" onClick={() => { setStart(null); setFirst(String(run.first ?? '')); setFinish(String(run.finish ?? '')) }}>Cancel</button></>}</div>}
    <div className="sp-fields">
      <label>400 m split (s)<input type="number" min="0.01" max="3600" step="0.01" placeholder="Optional" disabled={start !== null} value={first} onChange={e => setFirst(e.target.value)} /></label>
      <label>800 m total (s)<input type="number" min="0.01" max="3600" step="0.01" required disabled={start !== null} value={finish} onChange={e => setFinish(e.target.value)} /></label>
    </div>
    {problem && <p className="sp-error" role="alert">The finish must follow the 400 m split.</p>}
    <button className="sp-primary" disabled={!!problem || !finish || start !== null}>Save time</button>
  </form></>
}

export default function Athletics() {
  const { data, save, isExample, history } = useSportRecord(example, [empty, empty], valid, runs => {
    const g = gap(runs[1])
    return { label: '800 m lap gap', value: g === null ? '—' : g + ' s', count: runs.filter(r => gap(r) !== null).length, total: 2, pending: runs.filter(r => gap(r) === null).length, achieved: g === null ? null : g <= 5 }
  })
  const [show, setShow] = useState(!isExample)
  const [selected, setSelected] = useState(isExample ? 1 : 0)
  const [old, latest] = data.map(gap)
  const max = Math.max(1, ...data.flatMap(r => [r.first ?? 0, (r.finish ?? 0) - (r.first ?? 0)]))
  return <>
    <Heading title={(isExample ? 'Meera · ' : '') + '800 m pacing'} sub="Two 400 m laps · Training time trial · Goal of 5 s or less between laps" />
    <Metrics rows={[['Earlier finish', clock(data[0].finish), data[0].source], ['Latest finish', clock(data[1].finish), data[1].source],
      ['Latest lap gap', show && latest !== null ? latest + ' s' : '—', !show ? 'Splits hidden' : latest === null ? 'Split needed' : latest <= 5 ? 'Pacing goal met' : 'Outside pacing goal']]} />
    <div className="sp-grid">
      <div className="sp-panel">
        <div className="sp-between"><h3>Lap comparison</h3><button className="sp-secondary" onClick={() => setShow(!show)}>{show ? 'Hide splits' : 'Reveal splits'}</button></div>
        {show ? data.map((r, i) => <div key={i} className="sp-run"><div className="sp-between"><strong>{names[i]}</strong><small>{gap(r) === null ? 'Pacing unknown' : gap(r) + ' s gap'}</small></div>
          {r.first === null || r.finish === null ? <p>Record a 400 m split and a finish to compare laps.</p> :
            [r.first, +(r.finish - r.first).toFixed(2)].map((sec, j) => <div className="sp-bar" key={j}><span>Lap {j + 1}</span><div><i style={{ width: sec / max * 100 + '%' }} /></div><b>{sec} s</b></div>)}
        </div>) : <div className="sp-track"><svg viewBox="0 0 380 160" role="img" aria-label="Two laps of the athletics track">
          {[0,1,2,3,4].map(v => <rect key={v} x={12+v*8} y={8+v*8} width={356-v*16} height={144-v*16} rx={72-v*8} fill="none" stroke="currentColor" strokeWidth="2" opacity={1-v*.13}/>)}
          <path d="M262 118v36" stroke="currentColor" strokeWidth="4"/><text x="190" y="86" textAnchor="middle" fill="currentColor">2 × 400 m</text>
        </svg><p>{data[0].finish !== null && data[0].finish === data[1].finish ? 'Same finish time. How evenly were the laps run?' : 'Reveal both laps to inspect the pace.'}</p></div>}
        {show && latest !== null && old !== null && <p className="sp-note">The lap gap {latest === old ? 'stayed the same' : (latest < old ? 'narrowed' : 'widened') + ' by ' + +Math.abs(old - latest).toFixed(2) + ' s'}. {data[0].finish === data[1].finish ? 'The finish time stayed the same.' : ''}</p>}
      </div>
      <div className="sp-panel"><h3>Timing record</h3><Choice label="Run to edit" options={names} value={selected} onChange={setSelected}/>
        <RunEditor key={selected + JSON.stringify(data[selected])} target={names[selected]} run={data[selected]} commit={r => {
          const prev = data[selected]
          save(replaceAt(data, selected, r), names[selected] + ' · 400 m / 800 m · ' + timeLabel(prev.first) + ' / ' + timeLabel(prev.finish) + ' → ' + timeLabel(r.first) + ' / ' + timeLabel(r.finish) + ' · ' + r.source)
          setShow(true)
        }}/>
      </div>
    </div>{history}
  </>
}

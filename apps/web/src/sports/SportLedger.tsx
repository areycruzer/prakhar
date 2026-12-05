import { useState } from 'react'
import { Heading, Metrics, replaceAt, useSportRecord } from './records'
import { errors, exampleRows, ledgers } from './ledgers'
import type { Ledger, Row } from './ledgers'

function summarize(config: Ledger, r: Row) {
  return config.fields.filter(f => r[f.key]).map(f => f.label + ' ' + r[f.key]).join(' · ')
}
function rowLabel(id: string, r: Row) {
  switch (id) {
    case 'swimming': return r.pool + ' ' + r.stroke + ' · ' + r.duration + ' s'
    case 'gymnastics': return r.from + ' → ' + r.to + ' · ' + (+r.end - +r.start).toFixed(2) + ' s'
    case 'boxing': return 'Round ' + r.round + ' · ' + r.actual + '/' + r.plan + ' s'
    case 'kabaddi': return r.half + ' half · ' + r.beforeUs + '–' + r.beforeThem + ' → ' + r.afterUs + '–' + r.afterThem
    case 'handball': return r.unit + ' · ' + r.regain + ' · ' + (+r.end - +r.start).toFixed(2) + ' s'
    case 'wrestling': return r.bout + ' · Official ' + r.total + '–' + r.otherTotal
    case 'archery': return r.meet + ' · ' + r.attendance + (r.score ? ' · ' + r.score : '')
    case 'judo': return r.bout + ' · ' + r.time + ' s · ' + r.score + ' · ' + r.review
    case 'hockey': return r.possession + ' · ' + r.side + ' · ' + (r.receiver || 'No receiver')
    case 'table-tennis': return r.pattern + ' serve · ' + r.zone
    case 'volleyball': return r.rotation + ' · ' + r.server + ' → ' + r.group
    default: return r.lineup + ' · ' + r.area
  }
}
function Breakdown({ rows, id, config }: {rows: Row[]; id:string; config:Ledger}) {
  const groups = Array.from(new Set(rows.map(r => r[config.group])))
  const bars = groups.map(label => {
    const subset = rows.filter(r => r[config.group] === label)
    const m = config.metric(subset)
    return {label, value: m.value, width: m.total ? m.count / m.total : 0, issue:m.pending}
  })
  const make = (label:string, value:string, width:number) => ({label,value,width,issue:0})
  const chart = id === 'swimming' ? rows.map((r,i) => make('Length '+(i+1),r.duration+' s',+r.duration/Math.max(...rows.map(x=>+x.duration)))) :
    id === 'boxing' ? rows.map(r => make('Round '+r.round,r.actual+'/'+r.plan+' s',Math.min(1,+r.actual / +r.plan))) :
    id === 'wrestling' ? ['first','second'].map((k,i) => {
      const points = rows.reduce((s,r) => s + +r[k],0)
      const total = rows.reduce((s,r) => s + +r.first + +r.second,0)
      return make('Period '+(i+1),points+' pts',total ? points / total : 0)
    }) : id === 'archery' || id === 'judo' ? groups.map(g => {
      const count = rows.filter(r => r[config.group] === g).length
      return make(g,count+'/'+rows.length,count/rows.length)
    }) : bars
  return <div className="sp-breakdown"><h3>{config.chart}</h3>
    {rows.length ? chart.map(({label,value,width,issue},i) => <div className="sp-bar" key={i}><span>{label}</span><div><i style={{width:width*100+'%'}}/></div><b>{value}{issue ? ' · '+issue+' open' : ''}</b></div>) : <p>Save the first {config.noun} to see the breakdown.</p>}
  </div>
}
function defaults(config: Ledger) {
  return Object.fromEntries(config.fields.map(f=>[f.key,f.options?.[0] || ''])) as Row
}
function Editor({ config, value, change, submit, editing, cancel }: { config: Ledger; value: Row; change: (v: Row) => void; submit: () => void; editing:boolean; cancel: () => void }) {
  function patch(key: string, item: string) {
    const row = {...value,[key]:item}
    for (const f of config.fields) if (f.when && !f.when(row)) row[f.key] = ''
    change(row)
  }
  return <form className="sp-form" onSubmit={e => {e.preventDefault();submit()}}>
    {config.visual && config.fields.filter(f => f.key === config.visual?.key).map(f =>
      <fieldset className="sp-chooser" key={f.key}><legend>{f.label}</legend>
        <div className={'sp-zones sp-zones-'+config.visual?.style}>{(config.visual?.order ?? f.options ?? []).map(v =>
        <button type="button" key={v} onClick={() => patch(f.key,v)} aria-pressed={value[f.key] === v}>{v}</button>)}</div>
      </fieldset>)}
    <div className="sp-fields">{config.fields.filter(f => f.key !== config.visual?.key && (!f.when || f.when(value))).map(f =>
      <label key={f.key}>{f.label}{f.optional && <small>Optional</small>}
        {f.options ? <select value={value[f.key]} onChange={e => patch(f.key,e.target.value)}>{f.options.map(o => <option key={o}>{o}</option>)}</select> :
        <input value={value[f.key]} type={f.min === undefined ? 'text' : 'number'} min={f.min} max={f.max} step={f.step} required={!f.optional} maxLength={100}
          onChange={e => patch(f.key,e.target.value)}/>}
      </label>
    )}</div>
    <div className="sp-inline"><button className="sp-primary">{editing ? 'Save correction' : 'Log ' + config.noun}</button>
      {editing && <button type="button" onClick={cancel}>Cancel</button>}</div>
  </form>
}

export default function SportLedger({ sportId }: { sportId: string }) {
  const config = ledgers[sportId]
  const { data, save, history } = useSportRecord<Row[]>(exampleRows(config), [], rows => Array.isArray(rows) && rows.every(r => !errors(config,r,[])), config.metric)
  const [selected, choose] = useState<number | null>(null)
  const [draft, setDraft] = useState<Row>(() => defaults(config))
  const [problem,setProblem] = useState('')
  function edit(i: number | null) {
    setProblem('')
    choose(i)
    setDraft(i === null ? defaults(config) : data[i])
  }
  const metric = config.metric(data)
  function submit() {
    const row = Object.fromEntries(config.fields.map(f => [f.key, f.min !== undefined && draft[f.key] !== '' ? String(+draft[f.key]) : draft[f.key].trim()])) as Row
    const error = errors(config,row,data.filter((_,i) => i !== selected))
    if(error) {setProblem(error);return}
    const before = selected === null ? '' : summarize(config,data[selected]) + ' → '
    const next = selected === null ? [...data,row] : replaceAt(data,selected,row)
    save(next,config.noun + ' ' + ((selected ?? data.length)+1) + ' · ' + before + summarize(config,row))
    edit(null)
    if (selected === null) {
      const repeat = defaults(config)
      for (const k of ['lineup','pattern','zone','stroke','pool','start','rest','unit','rotation','group','half','raider','server','plan','attempt']) {
        if (k in row && (k !== 'start' || sportId === 'swimming')) repeat[k] = row[k]
      }
      if (sportId === 'kabaddi') { repeat.beforeUs=row.afterUs; repeat.beforeThem=row.afterThem }
      if (sportId === 'boxing') repeat.round=String(+row.round+1)
      setDraft(repeat)
    }
  }
  const notes = data.map((r,i) => <details className="sp-row" key={i}>
    <summary><span className="sp-index">{String(i+1).padStart(2,'0')}</span><span>{rowLabel(sportId,r)}</span><b>{r.outcome ?? ''}</b></summary>
    <div className="sp-evidence">{config.fields.map(f => r[f.key] && <div key={f.key}><small>{f.label}</small><strong>{r[f.key]}</strong></div>)}</div>
    <button type="button" className="sp-secondary" onClick={() => edit(i)}>Edit {config.noun} {i+1}</button>
  </details>)
  return <>
    <Heading title={config.title} sub={config.rule}/>
    <Metrics rows={[[metric.label,metric.value,metric.pending ? metric.pending+' awaiting review' : 'Current session'],
      ['Records',String(data.length),'Session log'], config.extra?.(data) ?? ['Awaiting review', String(metric.pending), 'Check the source record']]} />
    <div className="sp-grid sp-ledger">
      <div className="sp-panel sp-entries">
        <Breakdown rows={data} id={sportId} config={config}/>
        <div className="sp-between"><h3>Event log</h3><small>Expand a row for evidence</small></div>
        <div className="sp-list">{data.length ? data.map((r,i) => {
          const flag = config.flag?.(r,data) || (r.outcome === 'Unresolved' ? 'Unresolved observation' : '')
          return <div key={i} data-selected={i === selected}>{notes[i]}{flag && <p className="sp-flag">{flag}</p>}</div>
        }) : <p>No observations saved in this session.</p>}</div>
      </div>
      <div className="sp-panel sp-editor">
        <h3>{selected === null ? 'Add ' + config.noun : 'Edit ' + config.noun + ' ' + (selected+1)}</h3>
        <Editor config={config} value={draft} change={v => {setProblem('');setDraft(v)}} submit={submit} editing={selected !== null} cancel={() => edit(null)}/>
        {problem && <p role="alert" className="sp-error">{problem}</p>}
        {selected !== null && <p className="sp-hint">Previous values remain in the review history.</p>}
      </div>
    </div>{history}
  </>
}

import { useState } from 'react'
import { CloudUpload, LockKeyhole, RefreshCw, Server } from 'lucide-react'
import './sync.css'

type Kind='record'|'goal'
type ApiPayload = {athlete_id:string;sport:string;metric:string;protocol:string;[key:string]:string|number|boolean}
type Revision = { record_id:string; revision:number; payload:ApiPayload }
type Mutation = { mutation_id:string; kind:Kind; record_id:string; base_revision:number; payload:ApiPayload }
type Report = { as_of:string; groups:{ sport:string; protocol:string; metric:string; period:string; assessed:number; met:number }[] }
const api='http://127.0.0.1:8000'
const cohort='2026-12'
const base={sport:'cricket',metric:'target-zone-hits',protocol:'cricket-12-v1'}
const allowed=import.meta.env.DEV || ['localhost','127.0.0.1'].includes(location.hostname)

async function request<T>(path:string,init:RequestInit={},role='coach'):Promise<T>{
  const res=await fetch(api+path,{...init,headers:{'X-Demo-Role':role,'X-Demo-Org':'prakhar-showcase',...(init.body?{'Content-Type':'application/json'}:{})},signal:AbortSignal.timeout(4000)})
  if(!res.ok)throw Error('Local API returned '+res.status+'. Check the demo server and its current revisions.')
  return res.json() as Promise<T>
}

function savedCorrection() {
  try{
    const read=JSON.parse(localStorage.getItem('prakhar:sport:v1:cricket:example')??'null') as {data?:{call?:string;flagged?:boolean}[]}|null
    if(!read?.data||read.data.length!==12||read.data.some(v=>!v||!['Inside','Outside'].includes(v.call??'')||v.flagged))return null
    return read.data.filter(v=>v.call==='Inside').length
  }catch{return null}
}

export default function SyncDesk({language}:{language:'hi'|'en'}){
  const [notice,setNotice]=useState('')
  const [busy,setBusy]=useState(false)
  const [report,setReport]=useState<Report|null>(null)
  const [revision,setRevision]=useState<number|null>(null)
  const [feedback,setFeedback]=useState<{text:string;language:'hi'|'en';revision:number;provider:string}|null>(null)
  const [provider,setProvider]=useState('template')
  const [optIn,setOptIn]=useState(false)
  async function action(work:()=>Promise<void>){
    setBusy(true);setNotice('')
    try{await work()}catch(e){setNotice(e instanceof Error?e.message:'Could not reach local API. See the startup guide.')}finally{setBusy(false)}
  }
  async function publish(mode:'initial'|'revision'){
    const hits=mode==='initial'?8:savedCorrection()
    if(hits===null){setNotice('Open the fictional cricket session, resolve every delivery and save the review first.');return}
    const [{items: records},{items: goals}]=await Promise.all([
      request<{items:Revision[]}>('/v1/records?limit=500'),
      request<{items:Revision[]}>('/v1/goals?limit=500'),
    ])
    const updates:Mutation[]=[]
    function queue(kind:Kind,recordId:string,payload:ApiPayload){
      const head=(kind==='record'?records:goals).find(r=>r.record_id===recordId)
      if(head&&Object.keys(payload).every(k=>head.payload[k]===payload[k]))return
      if(mode==='initial'&&head)return
      const previous=head?.revision??0
      updates.push({mutation_id:recordId+'-r'+previous+'-n'+hits,kind,record_id:recordId,base_revision:previous,payload})
    }
    if(mode==='initial')for(let i=1;i<=19;i++){
      queue('goal','example-bowler-'+i,{...base,athlete_id:'demo-bowler-'+i,period:cohort,met:i<=13})
    }
    queue('record','kabir-accuracy',{...base,athlete_id:'demo-kabir',reviewed:true,hits,attempts:12,occurred_at:'2026-12-05'})
    queue('goal','kabir-target',{...base,athlete_id:'demo-kabir',period:cohort,met:hits>=8})
    if(updates.length){
      const response=await request<{results:{status:string}[]}>('/v1/sync',{method:'POST',body:JSON.stringify({mutations:updates})})
      if(response.results.some(r=>r.status==='conflict'))throw Error('A concurrent decision needs review. Read the current server snapshot before retrying.')
    }
    const current=await request<{items:Revision[]}>('/v1/timeline/demo-kabir')
    setRevision(current.items.find(r=>r.record_id==='kabir-accuracy')?.revision??null)
    setNotice(updates.length?'Published reviewed demo records. Refresh the officer view to see the new report.':'The server already has these records. No duplicate was created.')
  }
  return <section className="syncdesk"><div className="page-intro"><div><div className="eyebrow">LOCAL SERVICES</div><h1>Review synchronization</h1><p>Publish the fictional cricket cohort and inspect an independent officer snapshot.</p></div></div>
    {!allowed?<p className="sync-notice">Run the full stack locally to use the API. This showcase uses on-device records.</p>:<>
    <div className="sync-grid">
      <div className="sync-panel"><Server size={21}/><h2>Coach review</h2><p>The initial fixture has 20 bowlers. Review Kabir’s deliveries in the cricket workspace, then publish the current result.</p>
        <button disabled={busy} onClick={()=>void action(()=>publish('initial'))}>Initialize 20-person example</button>
        <button disabled={busy} onClick={()=>void action(()=>publish('revision'))}><CloudUpload size={16}/> Publish reviewed result</button>
        <a className="text-link" href="#sports/cricket">Open cricket workspace</a>
      </div>
      <div className="sync-panel"><LockKeyhole size={21}/><h2>Officer snapshot</h2><p>The snapshot refreshes separately and contains aggregate counts only.</p>
        <button disabled={busy} onClick={()=>void action(async()=>{setReport(await request<Report>('/v1/aggregate',{},'officer'));setNotice('Officer snapshot refreshed.')})}><RefreshCw size={16}/> Refresh report</button>
        {report&&<><small>Fetched {new Date(report.as_of).toLocaleTimeString()}</small>{report.groups.length?report.groups.map(group=><p key={group.protocol+'-'+group.period}><b>{group.met} / {group.assessed}</b> {group.sport} targets met · {group.period}</p>):<p>No authorized cohort reaches the reporting threshold yet.</p>}</>}
      </div>
    </div>
    {revision!==null&&<div className="sync-panel"><h2>Reviewed feedback</h2><p>Revision {revision} · {language==='hi'?'Hindi':'English'}.</p><label>Provider <select value={provider} onChange={e=>{setProvider(e.target.value);setOptIn(false)}}><option value="template">Reviewed template</option><option value="local">Configured laptop model</option><option value="cloud">Configured cloud model</option></select></label>
      {provider==='cloud'&&<label><input type="checkbox" checked={optIn} onChange={e=>setOptIn(e.target.checked)}/> Allow this synthetic measurement to use the configured cloud provider</label>}
      <button disabled={busy||provider==='cloud'&&!optIn} onClick={()=>void action(async()=>{const item=await request<{text:string}>('/v1/coach-text',{method:'POST',body:JSON.stringify({record_id:'kabir-accuracy',revision,language,provider,cue:'review',cloud_opt_in:optIn})});setFeedback({text:item.text,language,revision,provider})})}>Generate feedback</button>
      {feedback && feedback.language===language && feedback.revision===revision && feedback.provider===provider && <p lang={feedback.language}>{feedback.text}</p>}
    </div>}
    </>}
    {notice&&<p className="sync-notice" role="status">{notice}</p>}
  </section>
}

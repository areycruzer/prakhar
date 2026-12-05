import { lazy, Suspense, useState } from 'react'
import { ArrowLeft, ArrowRight, MonitorPlay } from 'lucide-react'
import './demo.css'

const Sports=lazy(()=>import('../sports/SportWorkspace'))
const Workflow=lazy(()=>import('../workflows/Workflows'))
const Studio=lazy(()=>import('../studio/Studio'))
const Sync=lazy(()=>import('../sync/SyncDesk'))
const chapters=[
 {name:'Athletics',span:'0:00–0:28',direction:'Reveal the lap splits. Both runs total 2:40. Look for the result that changed.',view:'athletics'},
 {name:'Badminton',span:'0:28–1:00',direction:'Open the six-corner drill. Review the delayed returns and compare the follow-up.',view:'badminton'},
 {name:'Motion studio',span:'1:00–1:20',direction:'Choose Ghost, change the clock and rotate the estimated motion twin. The default movement is an illustration.',view:'studio'},
 {name:'Cricket',span:'1:20–2:03',direction:'Ask the judge to pick a delivery. Flag it, review it and confirm the result.',view:'cricket'},
 {name:'Football',span:'2:03–2:42',direction:'Choose a possession and inspect the pass, receiver and outcome as a unit.',view:'football'},
 {name:'Samarth',span:'2:42–3:15',direction:'Review the adaptive setup and check which of Noor’s twelve appointments were accessible.',view:'samarth'},
 {name:'Development',span:'3:15–3:52',direction:'Choose a follow-up, record the result and inspect the athlete’s next action.',view:'coach'},
 {name:'Programme review',span:'3:52–4:30',direction:'Inspect the institution’s actions and filters. Local operators can open Review sync for the real cricket revision.',view:'officials'},
]
export default function Demo({language}:{language:'hi'|'en'}){
 const [step,setStep]=useState(0)
 const c=chapters[step]
 const isSport=['athletics','badminton','cricket','football'].includes(c.view)
 return <div className="demo">
   <div className="page-intro"><div><div className="eyebrow"><MonitorPlay size={14}/> PRESENTATION</div><h1>Match day to Monday practice</h1><p>Review the fictional academy cases, or jump to a sport the panel wants to see.</p></div></div>
   <nav className="demo-tabs" aria-label="Presentation chapters">{chapters.map((chapter,i)=>
      <button key={chapter.view} aria-current={step===i?'step':undefined} onClick={()=>setStep(i)}>{chapter.name}</button>)}</nav>
   <div className="demo-cue"><div><small>{c.span}</small><p>{c.direction}</p></div><div className="demo-arrows">
     <button aria-label="Previous scene" disabled={step===0} onClick={()=>setStep(step-1)}><ArrowLeft size={18}/></button>
     <button aria-label="Next scene" disabled={step===chapters.length-1} onClick={()=>setStep(step+1)}><ArrowRight size={18}/></button>
   </div></div>
   <Suspense fallback={<p>Opening scene…</p>}>
    {isSport?<Sports sportId={c.view} key={c.view}/>:c.view==='studio'?<Studio/>:<Workflow page={c.view} language={language} key={c.view}/>}
   </Suspense>
   {step===chapters.length-1&&<details className="demo-sync"><summary>Open the local review synchronization</summary><Suspense fallback={<p>Opening sync…</p>}><Sync language={language}/></Suspense></details>}
 </div>
}

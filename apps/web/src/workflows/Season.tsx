import { useState } from 'react'
import { report, round, score, sports, statusName, today, uid, type Session } from './model'
import { Card, Day, Empty, Form, Head, Input, People, Pill, Select, Stat, Tabs, Voice, useFlow } from './ui'

function Register() {
  const {db,save,t}=useFlow()
  return <details><summary>{t('Add athlete','खिलाड़ी जोड़ें')}</summary>
    <Form key={db.people.length} button={t('Create profile','प्रोफ़ाइल बनाएँ')} submit={v=>{
      const id=uid()
      const person={id,name:v.name,sport:v.sport,coach:v.coach,age:v.age,site:v.site,metric:v.metric,unit:v.unit,protocol:v.protocol,lower:v.direction==='less',max:v.max?Number(v.max):undefined}
      save({people:[...db.people,person],current:id})
    }}>
      <Input name="name" label={t('Display name','नाम')}/><Select name="sport" choices={sports} label={t('Sport','खेल')}/>
      <Input name="age" label={t('Age band','आयु वर्ग')} placeholder="U17"/><Input name="coach" label={t('Coach','प्रशिक्षक')} initial={db.assessor}/>
      <Input name="site" label={t('Centre','केंद्र')} initial={db.site}/><Input name="metric" label={t('Measure','माप')} placeholder={t('e.g. Target hits','जैसे सही लक्ष्य')}/>
      <Input name="unit" label={t('Unit','इकाई')} placeholder="s, cm, hits"/><Input name="max" label={t('Set size for counts','गिनती के लिए कुल प्रयास')} required={false} type="number" min={1} step={1}/>
      <Select name="direction" label={t('Goal direction','लक्ष्य की दिशा')} choices={[[ 'more', t('Higher','अधिक')],['less',t('Lower','कम')]]}/>
      <Input name="protocol" label={t('Repeatable setup','दोहराने योग्य व्यवस्था')}/>
    </Form>
  </details>
}

function Trend() {
  const {db,p,t,date,lang}=useFlow()
  const {series,goal,base,last,best,met,protocol}=report(db,p)
  if(!last) return <Card title={p.metric}><Empty>{t('Record the first observation to establish a baseline.','आधार तय करने के लिए पहला परिणाम दर्ज करें।')}</Empty></Card>
  const first=base??series[0]
  const delta=round(last.value-first.value)
  const high=p.max??Math.max(...series.map(s=>s.value),goal?.target??0,1)
  const summary=t(
    p.name+' recorded '+score(p,last.value)+' on '+date(last.day)+'. '+(goal?'Goal '+(p.lower?'at most ':'at least ')+score(p,goal.target)+'. '+goal.cue:''),
    p.name+' का '+date(last.day)+' का परिणाम '+score(p,last.value)+' है। '+(goal?'लक्ष्य '+(p.lower?'अधिकतम ':'कम से कम ')+score(p,goal.target)+' है। '+(goal.cueHi||goal.cue):''))
  return <>
    <Card title={p.metric} action={<Pill>{t('Matched sets','समान अभ्यास')} · {series.length}</Pill>}>
      <div className="wf-stats"><Stat label={t('Latest','नवीनतम')} value={score(p,last.value)}/><Stat label={t('Personal best','सर्वश्रेष्ठ')} value={score(p,best!)}/><Stat label={t('Change','बदलाव')} value={series.length>1?(delta>0?'+':'')+delta:'—'} sub={p.unit}/></div>
      <div className="wf-bars">{series.slice(-6).map(s=><div key={s.id} className="wf-bar"><span>{date(s.day)}</span><span className="wf-track"><i style={{width:100*s.value/high+'%'}}/>{goal&&<b style={{left:100*goal.target/high+'%'}}/>}</span><strong>{score(p,s.value)}</strong></div>)}</div>
      <p>{protocol}</p>{goal&&<small>{t('Vertical marker shows your goal.','खड़ी रेखा आपका लक्ष्य दिखाती है।')}</small>}
      {series.some(s=>s.splits)&&<div className="wf-list">{series.filter(s=>s.splits).map(s=><div key={s.id}>{s.splits!.join(' + ')} = {round(s.splits![0]+s.splits![1])} s · {t('gap','अंतर')} {s.value} s</div>)}</div>}
    </Card>
    <Card title={t('Coach feedback','प्रशिक्षक की सलाह')} action={goal&&<Pill warn={!met}>{goal.decision==='close'?statusName(t,'close'):met===undefined?t('Retest due','पुनः जाँच बाकी'):met?t('Goal met','लक्ष्य पूरा'):t('In progress','जारी')}</Pill>}>
      <div className="wf-cue">{summary}</div>
      {goal&&<p>{goal.coach} · {t('Retest by','पुनः जाँच')} {date(goal.due)}</p>}
      <Voice key={lang} text={summary}/>
      {goal?.note&&<p>{goal.note}</p>}
    </Card>
  </>
}

function RecordSet({retest=false}:{retest?:boolean}) {
  const {db,p,save,t,date}=useFlow()
  const {goal,base,protocol}=report(db,p)
  const isLaps=p.id==='meera'
  const [different,setDifferent]=useState(false)
  const [stamp,setStamp]=useState(0)
  const [source]=useState(()=>{
    try {return JSON.parse(localStorage.getItem('prakhar:sport-summary:'+p.sport.toLowerCase())??'null') as {value:string;label:string;session:string;example:boolean;pending:number;updatedAt:string}|null} catch {return null}
  })
  return <Card title={retest?t('Record a retest','पुनः जाँच दर्ज करें'):t('Add observation','परिणाम जोड़ें')}>
    {source&&<div className="wf-cue"><b>{t('Sports desk','खेल रिकॉर्ड')} · {source.example?t('Example','उदाहरण'):source.session}</b><br/>{source.label} · {source.value} · {date(source.updatedAt.slice(0,10))}<p>{t('Check athlete, setup and result before entering it here.','दर्ज करने से पहले खिलाड़ी, व्यवस्था और परिणाम जाँचें।')}</p></div>}
    {retest&&goal&&<p>{goal.cue} · {date(goal.due)}</p>}
    <Form key={stamp} button={retest?t('Save retest','पुनः जाँच सहेजें'):t('Save observation','परिणाम सहेजें')} submit={v=>{
      const splits=isLaps?[Number(v.first),Number(v.second)]:undefined
      const value=splits?round(Math.abs(splits[0]-splits[1])):Number(v.value)
      const s:Session={id:uid(),who:p.id,day:v.day,protocol:v.protocol,value,note:v.note,source:v.source,splits}
      if(retest && (!base||s.day<base.day||s.protocol!==base.protocol)) return t('Match the baseline setup and date order.','आधार की व्यवस्था और तारीख क्रम जाँचें।')
      save({sessions:[...db.sessions,s],...(retest&&goal?{goals:db.goals.map(g=>g.id===goal.id?{...g,retest:s.id,decision:undefined,reviewed:undefined,note:undefined}:g)}:{})})
      setDifferent(false);setStamp(x=>x+1)
    }}>
      <Day min={retest?base?.day:undefined}/><Input name="source" label={t('Witness or record ID','गवाह या अभिलेख संख्या')} initial={p.coach}/>
      {isLaps?<><Input name="first" type="number" min={0.001} label={t('First 400 m · s','पहले 400 मी · सेकंड')}/><Input name="second" type="number" min={0.001} label={t('Second 400 m · s','अगले 400 मी · सेकंड')}/></>:<Input name="value" type="number" min={0} max={p.max} step={p.max?1:'any'} label={p.metric+' · '+(p.max?'/'+p.max:p.unit)}/>}
      {!retest&&<Select name="series" label={t('Comparison','तुलना')} choices={[[ 'same',t('Same conditions','समान परिस्थितियाँ')],['new',t('Separate series','अलग शृंखला')]]} change={v=>setDifferent(v==='new')}/>}
      <Input key={String(different)} name="protocol" label={t('Protocol and conditions','विधि और परिस्थितियाँ')} initial={different?'':protocol} readOnly={!different} wide/>
      <Input name="note" label={t('Evidence or context','प्रमाण या संदर्भ')} wide/>
    </Form>
  </Card>
}

function Plans() {
  const {t,db,p,date,save}=useFlow()
  const {goal,all,base,work,met,retest}=report(db,p)
  const [edit,setEdit]=useState(false)
  if(!all.length)return <RecordSet/>
  const previous=db.goals.filter(g=>g.who===p.id&&g.id!==goal?.id)
  return <>
    <Card title={t('Goal & intervention','लक्ष्य और अभ्यास')} action={goal&&<button onClick={()=>setEdit(!edit)}>{edit?t('Back','वापस'):t('New goal','नया लक्ष्य')}</button>}>
      {edit||!goal?<Form button={t('Set goal','लक्ष्य तय करें')} submit={v=>{
        const b=all.find(s=>s.id===v.baseline)!
        if(v.due<b.day) return t('Retest date must follow the baseline.','पुनः जाँच की तारीख पहले परिणाम के बाद रखें।')
        save({goals:[{id:uid(),who:p.id,baseline:b.id,due:v.due,target:Number(v.target),cue:v.cue,coach:v.coach,minutes:Number(v.minutes)},...db.goals]});setEdit(false)
      }}>
        <Select name="baseline" label={t('Baseline','आधार')} choices={[...all].reverse().map(s=>[s.id,date(s.day)+' · '+score(p,s.value)+' · '+s.protocol])}/>
        <Input name="target" label={(p.lower?'≤ ':'≥ ')+p.metric} type="number" min={0} max={p.max} step={p.max?1:'any'}/>
        <Input name="cue" label={t('Agreed drill and cue','तय अभ्यास और निर्देश')} wide/>
        <Input name="coach" label={t('Responsible coach','प्रशिक्षक')} initial={p.coach}/>
        <Input name="minutes" label={t('Planned minutes','नियोजित मिनट')} type="number" min={1} step={1} initial={30}/>
        <Day name="due" label={t('Retest by','पुनः जाँच की तारीख')} initial={today(7)} future/>
      </Form>:<>
        <div className="wf-stats"><Stat label={t('Baseline','आधार')} value={base?score(p,base.value):'—'}/><Stat label={t('Goal','लक्ष्य')} value={(p.lower?'≤ ':'≥ ')+score(p,goal.target)}/><Stat label={t('Retest','पुनः जाँच')} value={retest?score(p,retest.value):'—'}/></div>
        <p>{base?.protocol}</p><div className="wf-cue">{goal.cue}</div><p>{goal.coach} · {goal.minutes} min · {date(goal.due)}</p>
        <p>{t('Completed work','पूरा अभ्यास')} · {work.some(w=>w.actual!=null)?work.reduce((n,w)=>n+(w.actual??0),0)+' min':'—'} · {work.length} {t('logs','अभिलेख')}</p>
        {goal.decision&&<p><Pill>{statusName(t,goal.decision)}</Pill> {goal.note} · {date(goal.reviewed!)}</p>}
        {retest&&<details><summary>{t('Review outcome','परिणाम की समीक्षा')} · {met?t('Goal met','लक्ष्य पूरा'):t('Below goal','लक्ष्य बाकी')}</summary><Form button={t('Save decision','निर्णय सहेजें')} submit={v=>{
          save({goals:db.goals.map(g=>g.id===goal.id?{...g,decision:v.decision,note:v.note,reviewed:today(),due:v.due}:g)})
        }}>
          <Select label={t('Decision','निर्णय')} name="decision" choices={['continue','change','close'].map(k=>[k,statusName(t,k)])}/>
          <Day name="due" initial={goal.due} future label={t('Review date','समीक्षा की तारीख')}/>
          <Input name="note" label={t('Reason and next step','कारण और अगला कदम')} wide/>
        </Form></details>}
      </>}
      {previous.length>0&&<details><summary>{t('Earlier plans','पुरानी योजनाएँ')} · {previous.length}</summary>{previous.map(g=><p key={g.id}>{date(g.due)} · {score(p,g.target)} · {g.cue} · {g.note}</p>)}</details>}
    </Card>
    {goal&&<RecordSet key={goal.id} retest/>}
    {goal&&<Card title={t('Training log','प्रशिक्षण अभिलेख')} wide><Form key={db.practice.length} button={t('Log practice','अभ्यास दर्ज करें')} submit={v=>{
      const actual=v.actual===''?undefined:Number(v.actual)
      if(['absent','inaccessible'].includes(v.attendance)&&actual) return t('Check attendance and completed minutes.','उपस्थिति और पूरे हुए मिनट जाँचें।')
      save({practice:[{id:uid(),who:p.id,goal:goal.id,day:v.day,planned:Number(v.planned),actual,note:v.note,attendance:v.attendance,coach:v.coach},...db.practice]})
    }}>
      <Day min={base?.day}/><Select name="attendance" label={t('Participation','भागीदारी')} choices={['attended','partial','absent','inaccessible'].map(k=>[k,statusName(t,k)])}/>
      <Input name="planned" label={t('Planned minutes','नियोजित मिनट')} initial={goal.minutes} type="number" min={1} step={1}/>
      <Input name="actual" label={t('Completed minutes · blank if unknown','पूरे मिनट · अज्ञात हो तो खाली रखें')} required={false} min={0} type="number" step={1}/>
      <Input name="coach" label={t('Coach','प्रशिक्षक')} initial={goal.coach}/><Input name="note" label={t('Drill or reason for change','अभ्यास या बदलाव का कारण')}/>
    </Form>{work.map(a=><p key={a.id}>{date(a.day)} · {statusName(t,a.attendance)} · {a.actual??'—'}/{a.planned} min · {a.note}</p>)}</Card>}
  </>
}

function Meet() {
  const {db,p,t,save,date}=useFlow()
  const rows=db.competitions.filter(c=>c.who===p.id).sort((a,b)=>b.day.localeCompare(a.day))
  const [status,setStatus]=useState('pending')
  return <>
    <Card title={t('Competition results','प्रतियोगिता परिणाम')}>
      {!rows.length&&<Empty>{t('No results recorded yet.','अभी कोई परिणाम नहीं है।')}</Empty>}
      {rows.map(c=><article key={c.id} className="wf-item">
        <div className="wf-row"><b>{c.event}</b><Pill warn={c.status==='pending'}>{statusName(t,c.status)}</Pill></div>
        <p>{date(c.day)} · {c.level} · {c.round}</p><strong>{c.result} {c.unit} {c.place&&' · #'+c.place} {c.field&&' / '+c.field}</strong>
        <p>{c.conditions} · {c.source} {c.verified&&' · '+date(c.verified)}</p>
        {c.status==='pending'&&<button onClick={()=>save({competitions:db.competitions.map(x=>x.id===c.id?{...x,status:'verified',verified:today()}:x)})}>{t('Confirm source checked','स्रोत जाँच की पुष्टि करें')}</button>}
      </article>)}
    </Card>
    <Card title={t('Log a competition','प्रतियोगिता दर्ज करें')}>
      <Form key={db.competitions.length} button={t('Save competition','प्रतियोगिता सहेजें')} submit={v=>{
        if(v.place&&v.field&&Number(v.place)>Number(v.field)) return t('Place exceeds field size.','स्थान कुल प्रतिभागियों से अधिक है।')
        save({competitions:[{id:uid(),who:p.id,day:v.day,event:v.event,level:v.level,round:v.round,result:v.result||'',unit:v.unit||'',place:v.place||'',field:v.field||'',conditions:v.conditions,status:v.status,source:v.source,verified:v.status==='verified'?today():undefined},...db.competitions]});setStatus('pending')
      }}>
        <Input name="event" label={t('Meet and event','प्रतियोगिता और इवेंट')}/><Day/>
        <Input name="level" label={t('Level','स्तर')}/><Input name="round" label={t('Round','चरण')}/>
        <Select name="status" label={t('Result status','परिणाम स्थिति')} choices={['pending','verified','withdrawn','dq'].map(k=>[k,statusName(t,k)])} change={setStatus}/>
        <Input name="source" label={t('Result sheet reference','परिणाम पत्र संदर्भ')}/>
        {!['withdrawn','dq'].includes(status)&&<><Input name="result" label={t('Result','परिणाम')}/><Input name="unit" label={t('Unit','इकाई')}/><Input name="place" label={t('Place','स्थान')} type="number" required={false} min={1} step={1}/><Input name="field" label={t('Field size','कुल प्रतिभागी')} required={false} type="number" min={1} step={1}/></>}
        <Input name="conditions" label={t('Conditions, opposition or role','परिस्थिति, प्रतिद्वंद्वी या भूमिका')} wide/>
      </Form>
    </Card>
  </>
}

function Timeline() {
  const {db,p,t,date}=useFlow()
  const {all,protocol}=report(db,p)
  const rows=[
    ...all.map(s=>({day:s.day,id:s.id,kind:t('Practice set','अभ्यास'),title:score(p,s.value),body:[s.protocol,s.note,s.source,s.protocol!==protocol?t('Separate series','अलग शृंखला'):''].filter(Boolean).join(' · ')})),
    ...db.practice.filter(a=>a.who===p.id).map(a=>({day:a.day,id:a.id,kind:t('Training','प्रशिक्षण'),title:(a.actual??'—')+'/'+a.planned+' min',body:statusName(t,a.attendance)+' · '+a.note})),
    ...db.competitions.filter(a=>a.who===p.id).map(a=>({day:a.day,id:a.id,kind:t('Competition','प्रतियोगिता'),title:a.event,body:a.result+' '+a.unit+' · '+statusName(t,a.status)})),
    ...db.reviews.filter(a=>a.who===p.id).map(a=>({day:a.day,id:a.id,kind:t('Review','समीक्षा'),title:statusName(t,a.action),body:a.owner+' · '+a.note})),
    ...db.adaptive.filter(a=>a.who===p.id).map(a=>({day:a.day,id:a.id,kind:'Samarth',title:a.value+' '+a.unit,body:a.assessor+' · '+a.note})),
    ...db.attempts.filter((a,i,arr)=>a.who===p.id&&arr.findIndex(b=>b.id===a.id)===i).map(a=>({day:a.day,id:a.id,kind:t('Assessment','आकलन'),title:a.station+' · '+statusName(t,a.status),body:a.method+' · '+a.note})),
  ].sort((a,b)=>b.day.localeCompare(a.day))
  return <Card title={t('Season timeline','सत्र का इतिहास')} wide>{!rows.length&&<Empty>{t('Your history will appear here.','आपका इतिहास यहाँ दिखेगा।')}</Empty>}{rows.map(r=><article className="wf-item" key={r.id}><div className="wf-row"><b>{r.title}</b><small>{date(r.day)} · {r.kind}</small></div><p>{r.body}</p></article>)}</Card>
}

export default function Season({coach=false}:{coach?:boolean}) {
  const {db,p,t,save,date}=useFlow()
  const [tab,setTab]=useState(coach?'plan':'trend')
  return <>
    <Head eyebrow={coach?'Guru Sahyog':'Pragati Darpan'} title={coach?t('Coaching desk','प्रशिक्षक कक्ष'):t('My season','मेरा सत्र')}><People/></Head>
    {coach&&<Card title={t('Retest queue','पुनः जाँच सूची')}>
      <div className="wf-queue">{db.people.map(person=>{
        const {goal,met}=report(db,person)
        const pending=goal&&goal.decision!=='close'&&!met
        return <button key={person.id} aria-pressed={p.id===person.id} onClick={()=>{save({current:person.id},'');setTab('plan')}}><b>{person.name}</b><small>{person.sport} · {goal?date(goal.due):t('No plan','योजना बाकी')}</small><span>{goal?.decision==='close'?statusName(t,'close'):pending&&goal.due<today()?t('Overdue','देरी'):met?t('Review goal','लक्ष्य समीक्षा'):t('Follow up','अनुवर्ती')}</span></button>
      })}</div>
    </Card>}
    <div className="wf-row"><p>{p.sport} · {p.age} · {p.site} · {p.coach}</p></div>
    <Tabs value={tab} onSelect={setTab} items={[[ 'trend',t('Progress','प्रगति')],['plan',t('Goals & retests','लक्ष्य और पुनः जाँच')],['meet',t('Competition','प्रतियोगिता')],['timeline',t('Time Machine','इतिहास')]]}/>
    <div className="wf-grid" key={p.id+tab}>
      {tab==='trend'?<><Trend/><RecordSet/><Card title={t('Roster','खिलाड़ी सूची')}><p>{db.people.length} {t('profiles saved on this device','प्रोफ़ाइल इस डिवाइस पर')}</p><Register/></Card></>:tab==='plan'?<Plans/>:tab==='meet'?<Meet/>:<Timeline/>}
    </div>
  </>
}

import { useState } from 'react'
import { round, sports, statusName, today, uid, type Attempt, type Fields, type Text, type DB, type StationGoal } from './model'
import { Card, Day, Empty, Form, Head, Input, People, Pill, Select, Stat, Tabs, Voice, useFlow } from './ui'
type Field=[string,string,string[]|number|undefined,boolean?]
type Station={id:string;name:string;unit:string;method:string[];guide:string;fields:Field[];lower?:boolean;count?:boolean}
export function stations(t:Text):Station[] {
  const clock=['Stopwatch','Electronic timing']
  const side=['Left','Right']
  return [
    {id:'jump',name:t('Standing broad jump','खड़ी लंबी कूद'),unit:'cm',method:['Tape'],guide:t('Record each jump separately. Check the line and measure to the agreed landing mark.','हर प्रयास अलग दर्ज करें। रेखा और उतरने का निशान जाँचें।'),fields:[['mark',t('Landing reference','उतरने का बिंदु'),['Nearer heel','Nearest contact']],['line',t('Takeoff line','प्रस्थान रेखा'),['Clear','Foul','Unclear'],true]]},
    {id:'shuttle',name:t('6 × 10 m shuttle','6 × 10 मी शटल'),unit:'s',method:clock,lower:true,guide:t('Retain the stopwatch total if a turn needs review.','मोड़ संदिग्ध हो तो भी घड़ी का समय सुरक्षित रखें।'),fields:[['legs',t('Completed legs','पूरी दूरियाँ'),0,true],['turns',t('Confirmed turns','पुष्ट मोड़'),0,true],['rule',t('Turn rule','मोड़ नियम'),['Line touch','Line crossing']]]},
    {id:'100m',name:t('100 m race','100 मी दौड़'),unit:'s',method:clock,lower:true,guide:t('Confirm the same runner at both ends and a common clock.','दोनों सिरों पर धावक और एक ही घड़ी की पुष्टि करें।'),fields:[['lane',t('Lane','लेन'),1,true],['start',t('Start','शुरुआत'),['Signal','First movement']],['finish',t('Timing evidence','समय का प्रमाण'),['Both ends confirmed','Finish only'],true]]},
    {id:'throw',name:t('Medicine-ball throw','मेडिसिन बॉल थ्रो'),unit:'m',method:['Tape'],guide:t('Measure to the first eligible impact. Check actual mass and style.','पहले मान्य निशान तक मापें। वजन और शैली जाँचें।'),fields:[['mass',t('Mass · kg','वजन · किग्रा'),0.01],['style',t('Style','शैली'),['Standing overhead','Standing chest','Seated chest']],['impact',t('Impact','निशान'),['First impact','Obscured','Bounce only'],true]]},
    {id:'800m',name:t('800 m race','800 मी दौड़'),unit:'s',method:clock,lower:true,guide:t('Enter a witnessed total. Leave both splits blank when unavailable.','पुष्ट कुल समय दर्ज करें। चक्करों का समय न हो तो दोनों खाली रखें।'),fields:[['course',t('Course','दूरी'),['2 × 400 m']],['bib',t('Bib or runner ID','धावक संख्या'),undefined,true],['lap1',t('First lap · s','पहला चक्कर · सेकंड'),0.01,true],['lap2',t('Second lap · s','दूसरा चक्कर · सेकंड'),0.01,true]]},
    {id:'squat',name:t('Squat','स्क्वाट'),unit:'reps',method:['Observed count'],count:true,guide:t('Count complete returns only. Store partial repetitions separately.','केवल पूरी वापसी गिनें। आंशिक प्रयास अलग रखें।'),fields:[['depth',t('Depth target','गहराई लक्ष्य'),undefined],['support',t('Stance and support','मुद्रा और सहारा'),undefined],['tempo',t('Tempo and load','गति और भार'),undefined],['partial',t('Partial repetitions','आंशिक प्रयास'),0,true]]},
    {id:'balance',name:t('Single-leg balance','एक पैर पर संतुलन'),unit:'s',method:['Stopwatch'],guide:t('Time a witnessed hold. Note resets and permitted aids.','संतुलन का समय, सहारा और फिर से शुरुआत दर्ज करें।'),fields:[['side',t('Support leg','सहारा देने वाला पैर'),side],['aids',t('Aids and footwear','सहारा और जूते'),undefined],['eyes',t('Eyes','आँखें'),['Open','Closed']],['cap',t('Limit · s','सीमा · सेकंड'),0.1],['resets',t('Resets','फिर से शुरुआत'),0,true]]},
    {id:'push',name:t('Push-ups','पुश-अप'),unit:'reps',method:['Observed count'],count:true,guide:t('Use the agreed depth and return criteria. Exclude incomplete cycles.','तय गहराई और वापसी के अनुसार पूर्ण प्रयास गिनें।'),fields:[['support',t('Support points','सहारे के बिंदु'),['Standard','Adapted']],['depth',t('Depth and return rule','गहराई और वापसी नियम'),undefined],['partial',t('Partial repetitions','आंशिक प्रयास'),0,true]]},
    {id:'10m',name:t('10 m sprint','10 मी स्प्रिंट'),unit:'s',method:clock,lower:true,guide:t('Confirm the measured 10 m course. Compare identical start triggers.','10 मी की दूरी और एक ही शुरुआत विधि जाँचें।'),fields:[['trigger',t('Start trigger','शुरुआत संकेत'),['Movement','Beam','Signal']],['stance',t('Stance','मुद्रा'),undefined],['finish',t('Finish rule','समाप्ति नियम'),undefined]]},
    {id:'vertical',name:t('Vertical jump','ऊर्ध्व कूद'),unit:'cm',method:['Wall reach difference','Instrument'],guide:t('Record measured height. Keep wall and instrument results separate.','मापी गई ऊँचाई दर्ज करें। दीवार और यंत्र के परिणाम अलग रखें।'),fields:[['type',t('Jump type','कूद प्रकार'),['Countermovement','Static']],['arms',t('Arm use','हाथों का प्रयोग'),['Free','Fixed']]]},
    {id:'bowling',name:t('Cricket bowling','क्रिकेट गेंदबाज़ी'),unit:'ms',method:['Frame review'],lower:false,guide:t('Record the interval between foot contacts. Hidden release stays unknown. Timing has no best direction.','दोनों पैरों के संपर्क का अंतर दर्ज करें। छिपा रिलीज़ अज्ञात रखें।'),fields:[['arm',t('Bowling arm','गेंदबाज़ी हाथ'),side],['view',t('View','दृश्य'),['Side','Rear']],['back',t('Back foot · ms','पिछला पैर · मिलीसेकंड'),0,true],['front',t('Front foot · ms','अगला पैर · मिलीसेकंड'),0,true],['release',t('Release · ms','रिलीज़ · मिलीसेकंड'),0,true],['follow',t('Follow-through · ms','फॉलो थ्रू · मिलीसेकंड'),0,true]]},
    {id:'footwork',name:t('Badminton footwork','बैडमिंटन फुटवर्क'),unit:'s',method:['Stopwatch','Frame review'],lower:true,guide:t('Measure outer contact to first return to the marked base.','बाहरी संपर्क से चिह्नित आधार पर वापसी तक का समय लें।'),fields:[['corner',t('Feed direction','दिशा'),['Front left','Front right','Mid left','Mid right','Rear left','Rear right']],['base',t('Marked base and pattern','आधार और क्रम'),undefined],['split',t('Split step','स्प्लिट स्टेप'),['Seen','Hidden'],true],['plant',t('Plant','पैर का संपर्क'),['Seen','Hidden'],true]]}
  ]
}
export function comparableKey(a:Attempt,s:Station) {
  return JSON.stringify([a.who,a.sport,a.station,a.protocol,a.method,a.surface,...s.fields.filter(f=>!f[3]).map(f=>a.details[f[0]])])
}
export function latestAttempts(all:Attempt[]) {
  const byId=new Map<string,Attempt>()
  for(const a of all) if((byId.get(a.id)?.revision??0)<a.revision)byId.set(a.id,a)
  return [...byId.values()]
}
export function validateAttempt(s:Station,v:Fields,t:Text) {
  if(v.status!=='confirm')return
  if(!v.value || !Number.isFinite(+v.value)||+v.value<0||(!s.count && +v.value===0))return t('Enter a valid measurement.','सही माप दर्ज करें।')
  if(s.id==='jump'&&v.line!=='Clear'||s.id==='shuttle'&&(+v.legs!==6||+v.turns!==5)||s.id==='100m'&&v.finish!=='Both ends confirmed'||s.id==='throw'&&v.impact!=='First impact')
    return t('Evidence is incomplete. Save for review or mark invalid.','प्रमाण अधूरा है। समीक्षा के लिए रखें या अमान्य करें।')
  if(s.id==='800m'&&(v.lap1||v.lap2)&&(!v.lap1||!v.lap2||round(+v.lap1 + +v.lap2)!==round(+v.value)))return t('Reconcile both lap times with the total, or clear both.','दोनों चक्करों का समय कुल से मिलाएँ या दोनों खाली रखें।')
  if(s.id==='balance'&&+v.value>+v.cap)return t('Held time exceeds the limit.','समय सीमा से अधिक है।')
  if(s.id==='bowling'&&(round(+v.front - +v.back)!==round(+v.value)||v.release&&+v.release<+v.front||v.follow&&+v.follow<+(v.release||v.front)))return t('Check contact interval and event order.','संपर्क समय और क्रम जाँचें।')
}
function Entry({station:s,editing,previous,cancel}:{station:Station;editing?:Attempt;previous?:Attempt;cancel:()=>void}) {
  const {db,p,t,save}=useFlow()
  const [state,setState]=useState(editing?.status??'confirm')
  const needsValue=state==='confirm'
  const observed=['confirm','invalid','review','incomplete'].includes(state)
  const ref=editing??previous
  return <Card title={editing?t('Revise attempt','प्रयास में संशोधन'):s.name} action={<Pill>{t('Manual','मैनुअल')}</Pill>}>
    <p>{s.guide}</p>
    <Form button={editing?t('Save revision','संशोधन सहेजें'):t('Save attempt','प्रयास सहेजें')} cancel={editing?cancel:undefined} submit={v=>{
      const problem=validateAttempt(s,v,t)
      if(problem)return problem
      const details:Fields={}
      for(const [name] of s.fields)details[name]=v[name]??''
      const a:Attempt={id:editing?.id??uid(),who:p.id,day:v.day,station:s.id,sport:v.sport,protocol:v.protocol,assessor:v.assessor,method:v.method,surface:v.surface,details,status:state,value:observed&&v.value!==''?Number(v.value):null,note:v.note,revision:(editing?.revision??0)+1,reason:v.reason??'',time:new Date().toISOString()}
      save({attempts:[a,...db.attempts]});cancel()
    }}>
      <Select name="status" label={t('Attempt status','प्रयास स्थिति')} choices={['confirm','review','invalid','incomplete','absent','declined','inaccessible','unavailable'].map(k=>[k,statusName(t,k)])} initial={state} change={setState}/>
      <Day initial={editing?.day}/><Select name="sport" label={t('Sport','खेल')} choices={sports} initial={ref?.sport??p.sport}/>
      <Input name="assessor" label={t('Assessor','आकलनकर्ता')} initial={ref?.assessor??db.assessor}/>
      <Input name="protocol" label={t('Protocol version','विधि संस्करण')} initial={ref?.protocol??'Training v1'}/>
      <Input name="surface" label={t('Surface','सतह')} initial={ref?.surface??''} required={needsValue}/>
      <Select name="method" label={t('Measurement method','माप विधि')} choices={s.method} initial={ref?.method}/>
      {observed&&<><Input name="value" label={t('Result','परिणाम')+' · '+s.unit} type="number" min={0} step={s.count?1:'any'} required={needsValue} initial={editing?.value??''}/>
        {s.fields.map(([name,label,opt,observation])=>{
          const initial=(observation?editing:ref)?.details[name]??''
          if(Array.isArray(opt))return <Select key={name} name={name} label={label} choices={opt} initial={initial||opt[0]}/>
          return <Input key={name} name={name} label={label} initial={initial} required={needsValue&&!['lap1','lap2','release','follow'].includes(name)} type={opt==null?'text':'number'} min={opt} step={['legs','turns','lane','resets','partial'].includes(name)?1:'any'}/>
        })}</>}
      <Input name="note" label={t('Evidence or notes','प्रमाण या टिप्पणी')} initial={editing?.note} required={state!=='confirm'} wide/>
      {editing&&<Input name="reason" label={t('Reason for correction','सुधार का कारण')} wide/>}
    </Form>
  </Card>
}
export function getStationProgress(db:DB,ref:Attempt,s:Station) {
  const key=comparableKey(ref,s)
  const matched=latestAttempts(db.attempts).filter(a=>a.station===s.id&&a.status==='confirm'&&a.value!==null&&comparableKey(a,s)===key)
  const best=matched.length&&s.id!=='bowling'?(s.lower?Math.min:Math.max)(...matched.map(a=>a.value!)):null
  const plans=(db.assessmentGoals??[]).filter(g=>{
    const original=db.attempts.find(a=>a.id===g.reference&&a.revision===g.revision)
    return original&&original.station===s.id&&comparableKey(original,s)===key
  })
  const plan:StationGoal|undefined=plans[0]
  const eligible=plan?matched.filter(a=>a.day>=plan.day):[]
  const met=plan&&eligible.length?eligible.some(a=>s.lower?a.value!<=plan.target:a.value!>=plan.target):undefined
  return {matched,best,plan,met,plans}
}
function StationPlan({reference,station}:{reference:Attempt;station:Station}) {
  const {db,t,date,save}=useFlow()
  const {best,plan,met,plans}=getStationProgress(db,reference,station)
  const delta=plan&&best!==null?round(best-plan.baseline):null
  return <>
    {plan&&<div className="wf-cue"><div className="wf-row"><b>{t('Goal','लक्ष्य')} {station.lower?'≤':'≥'} {plan.target} {station.unit}</b><Pill warn={!met}>{met===undefined?t('Awaiting valid result','मान्य परिणाम बाकी'):met?t('Goal met','लक्ष्य पूरा'):t('Goal open','लक्ष्य बाकी')}</Pill></div>
      <p>{t('Baseline','आधार')} {plan.baseline} {station.unit} {delta!==null?' · Δ '+(delta>0?'+':'')+delta+' '+station.unit:''}</p>
      <p>{plan.cue}</p><small>{plan.owner} · {t('Retest by','पुनः जाँच')} {date(plan.due)}</small>
    </div>}
    {best!==null&&<details><summary>{plan?t('Set next assessment goal','अगला लक्ष्य तय करें'):t('Set assessment goal','आकलन लक्ष्य तय करें')}</summary>
      <Form key={plans.length} button={t('Save goal','लक्ष्य सहेजें')} submit={v=>{
        const next:StationGoal={reference:reference.id,revision:reference.revision,target:+v.target,baseline:best,due:v.due,cue:v.cue,owner:v.owner,day:today()}
        save({assessmentGoals:[next,...(db.assessmentGoals??[])]})
      }}>
        <Input name="target" label={t('Target','लक्ष्य')+' · '+station.unit} type="number" min={station.count?0:0.001} step={station.count?1:'any'}/>
        <Day name="due" label={t('Retest by','पुनः जाँच')} initial={today(7)} min={today()} future/>
        <Input name="owner" label={t('Coach','प्रशिक्षक')} initial={reference.assessor}/>
        <Input name="cue" label={t('Practice cue','अभ्यास निर्देश')}/>
      </Form>
      {plans.slice(1).map((g,i)=><p key={i}>{date(g.day)} · {g.target} {station.unit} · {g.cue}</p>)}
    </details>}
  </>
}
export default function Fitness() {
  const {db,p,t,date,save}=useFlow()
  const definitions=stations(t)
  const station=definitions.find(s=>s.id===db.station)??definitions[0]
  const index=definitions.indexOf(station)
  const [editing,setEdit]=useState<Attempt>()
  const [focus,setFocus]=useState('')
  const [sport,setSport]=useState('')
  const [valid,setValid]=useState(false)
  const all=latestAttempts(db.attempts).filter(a=>a.who===p.id)
  const selected=all.filter(a=>a.station===station.id&&(!sport||a.sport===sport))
  const ref=selected.find(a=>a.id===focus)??selected.find(a=>a.status==='confirm')??selected[0]
  const {matched,best}=ref?getStationProgress(db,ref,station):{matched:[],best:null}
  const summary=station.name+' · '+(station.id==='bowling'?t('Confirmed attempts','पुष्ट प्रयास')+' '+matched.length:best===null?t('No confirmed result','पुष्ट परिणाम नहीं'):t('Best matched result','सर्वश्रेष्ठ समान परिणाम')+' '+best+' '+station.unit)
  const pick=(station:string,who=p.id)=>{setEdit(undefined);setFocus('');setSport('');save({station,current:who},'')}
  return <>
    <Head eyebrow={t('Gati Lab · Manual register','गति लैब · मैनुअल रजिस्टर')} title={t('Assessment day','आकलन दिवस')}><People onPick={who=>pick(station.id,who)}/></Head>
    <div className="wf-row"><Tabs value={index<5?'up':'extra'} onSelect={x=>pick(definitions[x==='up'?0:5].id)} items={[[ 'up',t('UP stations · 5','यूपी परीक्षण · 5')],['extra',t('Training drills · 7','अभ्यास · 7')]]}/><button onClick={()=>pick(station.id,db.people[(db.people.indexOf(p)+1)%db.people.length].id)}>{t('Next athlete','अगला खिलाड़ी')} →</button></div>
    <div className="wf-queue wf-stations">{(index<5?definitions.slice(0,5):definitions.slice(5)).map(s=><button key={s.id} aria-pressed={s.id===station.id} onClick={()=>pick(s.id)}><small>{s.unit} · {all.filter(a=>a.station===s.id&&a.status==='confirm').length} {t('valid','मान्य')}</small><b>{s.name}</b></button>)}</div>
    <p>{t('Training records only. Admission marks are off. Fields marked * are optional.','केवल अभ्यास के अभिलेख। प्रवेश अंक बंद हैं। * वाले फ़ील्ड वैकल्पिक हैं।')}</p>
    <div className="wf-grid">
      <Entry key={p.id+station.id+(editing?.id??db.attempts.length)} station={station} editing={editing} previous={ref} cancel={()=>{setEdit(undefined);setFocus('')}}/>
      <Card title={t('Attempt history','प्रयास इतिहास')} action={<Pill>{selected.length} {t('recorded','दर्ज')}</Pill>}>
        <div className="wf-row"><select aria-label={t('Filter sport','खेल छाँटें')} value={sport} onChange={e=>{setSport(e.target.value);setFocus('')}}><option value="">{t('All sports','सभी खेल')}</option>{sports.map(x=><option key={x}>{x}</option>)}</select>
          <label className="wf-check"><input type="checkbox" checked={valid} onChange={e=>setValid(e.target.checked)}/>{t('Valid only','केवल मान्य')}</label></div>
        {ref&&<><div className="wf-stats"><Stat label={t('Matched valid','समान मान्य')} value={matched.length}/><Stat label={t('Best','सर्वश्रेष्ठ')} value={station.id==='bowling'||best==null?'—':best+' '+station.unit}/></div><p>{ref.sport} · {ref.protocol} · {ref.method} · {ref.surface}</p><Voice text={summary}/>{station.id!=='bowling'&&<StationPlan key={ref.id+ref.revision} reference={ref} station={station}/>}</>}
        {!selected.some(a=>!valid||a.status==='confirm')&&<Empty>{t('No attempts for this filter.','इस चयन में प्रयास नहीं हैं।')}</Empty>}
        {selected.filter(a=>!valid||a.status==='confirm').map(a=><article className="wf-item" key={a.id}>
          <div className="wf-row"><strong>{a.value===null?'—':a.value+' '+station.unit}</strong><Pill warn={a.status!=='confirm'}>{statusName(t,a.status)}</Pill></div>
          <p>{date(a.day)} · {a.sport} · {a.assessor} · {a.method}</p>
          <small>{station.fields.map(([key,label])=>a.details[key]?label+' '+a.details[key]:'').filter(Boolean).join(' · ')}</small>
          <p>{a.note} {a.reason}</p>
          <div className="wf-actions"><button onClick={()=>{setEdit(a);document.querySelector('.wf-form')?.scrollIntoView({block:'center'})}}>{t('Edit attempt','प्रयास बदलें')}</button>
            <button aria-pressed={a.id===ref?.id} onClick={()=>setFocus(a.id)}>{t('Compare setup','व्यवस्था मिलाएँ')}</button></div>
          {a.revision>1&&<details><summary>{t('Revision history','संशोधन इतिहास')} · {a.revision}</summary>{db.attempts.filter(x=>x.id===a.id).map(x=><p key={x.revision}>v{x.revision} · {x.value??'—'} {station.unit} · {statusName(t,x.status)} · {x.assessor} · {new Date(x.time).toLocaleString()} · {x.reason||x.note}</p>)}</details>}
        </article>)}
      </Card>
    </div>
  </>
}

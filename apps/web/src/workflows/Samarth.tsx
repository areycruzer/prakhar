import { useState } from 'react'
import { round, statusName, today, uid, type Fields, type Setup, type Ticket } from './model'
import { Card, Day, Empty, Form, Head, Input, People, Pill, Select, Stat, Tabs, Voice, useFlow } from './ui'

export function TicketView({ticket,office=false}:{ticket:Ticket;office?:boolean}) {
  const {db,t,save,date}=useFlow()
  const {planned,accessible,attended}=ticket
  const who=db.people.find(a=>a.id===ticket.who)!
  function update(patch:Partial<Ticket>,entry:string) {
    const next={...ticket,...patch,history:[today()+' · '+entry,...ticket.history]}
    save({tickets:db.tickets.map(a=>a.id===ticket.id?next:a)})
  }
  return <Card title={ticket.id+' · '+who.name} action={<Pill warn={ticket.status!=='closed'}>{statusName(t,ticket.status)}</Pill>}>
    <div className="wf-stats"><Stat label={t('Planned','नियोजित')} value={planned}/><Stat label={t('Accessible','सुलभ')} value={accessible}/><Stat label={t('Attended','उपस्थित')} value={attended}/></div>
    <p>{t('Participation','भागीदारी')} · {accessible?attended+'/'+accessible:t('No opportunity','कोई अवसर नहीं')} &nbsp; {t('Training exposure','अभ्यास')} · {attended}/{planned}</p>
    <div className="wf-cue">{ticket.request}<p>{ticket.dates}</p></div>
    <p>{ticket.owner} · {t('Due','समय सीमा')} {date(ticket.due)} · {t('Opened','दर्ज')} {date(ticket.opened)}</p>
    {ticket.offer&&<p><b>{t('Replacement','वैकल्पिक सत्र')}</b> · {ticket.offer}</p>}
    {ticket.status==='reported'&&<Form key={ticket.history.length} button={t('Record replacement offer','विकल्प दर्ज करें')} submit={v=>{
      update({status:'offered',offer:v.day+' · '+v.offer,owner:v.owner},v.owner+' · '+v.day+' · '+v.offer)
    }}>
      <Input name="owner" label={t('Site officer','केंद्र अधिकारी')} initial={ticket.owner}/>
      <Day label={t('Replacement date','विकल्प की तारीख')} future min={ticket.opened}/>
      <Input wide name="offer" label={t('Space, route and access checks','स्थान, मार्ग और पहुँच जाँच')}/>
    </Form>}
    {ticket.status==='offered'&&office&&<p>{t('Awaiting athlete confirmation in Samarth.','समर्थ में खिलाड़ी की पुष्टि बाकी है।')}</p>}
    {ticket.status==='offered'&&!office&&<Form button={t('Save athlete response','खिलाड़ी का उत्तर सहेजें')} submit={v=>{
      if(v.action==='used'&&ticket.offer&&ticket.offer.slice(0,10)>today())return t('Confirm use after the replacement date.','वैकल्पिक सत्र के बाद उपयोग की पुष्टि करें।')
      update(v.action==='used'?{status:'closed',used:today()}:{status:'reported',used:undefined},who.name+' · '+v.action+' · '+v.note)
    }}>
      <Select name="action" label={t('Athlete response','खिलाड़ी का उत्तर')} choices={[[ 'used',t('Used replacement · close','विकल्प उपयोग किया · बंद करें')],['reopen',t('Could not use · reopen','उपयोग नहीं हुआ · फिर खोलें')]]}/>
      <Input name="note" label={t('Confirmation or barrier','पुष्टि या बाधा')}/>
    </Form>}
    {ticket.status==='closed'&&<p>{t('Replacement used','विकल्प का उपयोग हुआ')} · {date(ticket.used!)}. {t('Original closures remain in the register.','पहले की बंद तारीखें यथावत हैं।')}</p>}
    <p>{t('Facility repair','सुविधा की मरम्मत')} · {ticket.repair??t('Verification pending','सत्यापन बाकी')}</p>
    {office&&!ticket.repair&&<details><summary>{t('Verify facility repair','मरम्मत सत्यापित करें')}</summary><Form button={t('Record verification','सत्यापन दर्ज करें')} submit={v=>update({repair:today()+' · '+v.evidence},v.evidence)}><Input name="evidence" wide label={t('Verifier and evidence','सत्यापनकर्ता और प्रमाण')}/></Form></details>}
    <details><summary>{t('Request history','अनुरोध इतिहास')} · {ticket.history.length}</summary>{ticket.history.map((s,i)=><p key={i}>{s}</p>)}</details>
  </Card>
}

function NewTicket({who}:{who:string}) {
  const {db,save,t}=useFlow()
  return <Card title={t('Request access','पहुँच का अनुरोध')}>
    <p>{t('Only include practical requirements you agree to show the site officer. This local demo sends no messages.','केवल वे आवश्यकताएँ लिखें जो आप अधिकारी को बताना चाहते हैं। यह डेमो कोई संदेश नहीं भेजता।')}</p>
    <Form key={db.tickets.length} button={t('Log request','अनुरोध दर्ज करें')} submit={v=>{
      const planned=+v.planned,accessible=+v.accessible,attended=+v.attended
      if(attended>accessible||accessible>planned)return t('Attendance cannot exceed access. Access cannot exceed planned sessions.','उपस्थिति सुलभ सत्रों से और सुलभ सत्र नियोजित सत्रों से अधिक नहीं हो सकते।')
      const id='A'+uid().slice(0,7)
      save({tickets:[{id,who,opened:today(),dates:v.dates,planned,accessible,attended,request:v.request,owner:v.owner,due:v.due,status:'reported',history:[today()+' · '+v.request]},...db.tickets]})
    }}>
      <Input name="planned" type="number" min={1} step={1} label={t('Planned sessions','नियोजित सत्र')}/>
      <Input name="accessible" type="number" min={0} step={1} label={t('Accessible sessions','सुलभ सत्र')}/>
      <Input name="attended" type="number" min={0} step={1} label={t('Attended sessions','उपस्थित सत्र')}/>
      <Input name="dates" label={t('Affected dates','प्रभावित तारीखें')}/>
      <Input name="request" label={t('Barrier and requested alternative','बाधा और आवश्यक विकल्प')} wide/>
      <Input name="owner" label={t('Responsible officer','जिम्मेदार अधिकारी')}/>
      <Day name="due" label={t('Response due','उत्तर की तारीख')} initial={today(3)} min={today()} future/>
    </Form>
  </Card>
}
const tasks=['Wheelchair propulsion','Seated shot put','Seated medicine ball','Custom movement','Manual assessment']
const markers=['Shoulder','Wrist','Hip','Knee','Ankle','Wheel or implement']
function SetupForm({who,previous}:{who:string;previous?:Setup}) {
  const {db,t,save}=useFlow()
  const [task,setTask]=useState(previous?.task??tasks[0])
  const seated=task.startsWith('Seated')
  const usePrevious=task===previous?.task
  const fields:[string,string][]=[
    ['equipment',t('Equipment or support','उपकरण या सहारा')],['surface',t('Surface and slope','सतह और ढलान')],
    ['method',t('Measurement method','माप विधि')],['assistance',t('Agreed assistance','तय सहायता')],
    ...(task===tasks[0]?[[ 'course',t('Course and distance','मार्ग और दूरी')],['wheels',t('Chair and wheel setup','कुर्सी और पहिए')],['start',t('Start method','आरंभ विधि')]] as [string,string][]:[]),
    ...(seated?[[ 'mass',t('Implement mass · kg','भार · किग्रा')],['side',t('Throwing side','फेंकने की ओर')],['seat',t('Orientation and supports','दिशा और सहारे')],['origin',t('Measurement origin','माप का प्रारंभ बिंदु')]] as [string,string][]:[]),
    ['limit',t('Stop or recalibrate when','कब रोकें या पुनः जाँचें')],['unit',t('Measurement unit','माप इकाई')]
  ]
  return <Card title={t('Athlete-selected setup','खिलाड़ी की चुनी व्यवस्था')}>
    <Form button={t('Save setup','व्यवस्था सहेजें')} submit={v=>{
      const config:Fields={},view:Fields={}
      for(const [k] of fields)config[k]=v[k]
      for(const marker of markers)view[marker]=v[marker]
      const setup={id:uid(),who,day:today(),task,config,view,approved:v.approval==='yes'}
      save({setups:[setup,...db.setups]})
    }}>
      <Select name="task" label={t('Task','कार्य')} choices={tasks} initial={task} change={setTask}/>
      {fields.map(([name,label])=><Input key={name+task} name={name} label={label} type={name==='mass'?'number':'text'} min={name==='mass'?0.01:undefined} initial={usePrevious?previous?.config[name]:name==='unit'?(seated?'m':task===tasks[0]?'s':''):''}/>)}
      <details className="wf-full"><summary>{t('Visibility and applicability','दृश्यता और प्रासंगिकता')}</summary>
        <div className="wf-form">{markers.map(marker=><Select key={marker+task} name={marker} label={marker} initial={usePrevious?previous?.view[marker]:'unassessed'} choices={[[ 'unassessed',t('Unassessed','जाँच बाकी')],['visible',t('Observable','दृश्य')],['hidden',t('Hidden','छिपा')],['excluded',t('Not applicable','लागू नहीं')],['unsupported',t('Unsupported','असमर्थित')]]}/>)}</div>
      </details>
      <Select name="approval" label={t('Setup agreement','व्यवस्था सहमति')} choices={[[ 'no',t('Draft','प्रारूप')],['yes',t('Athlete and specialist agreed','खिलाड़ी और विशेषज्ञ सहमत')]]}/>
    </Form>
    <p>{t('Manual measurements only. Changing a setup creates a separate series. Hidden or excluded markers never generate angles, classifications or scores.','केवल मैनुअल माप। व्यवस्था बदलने से अलग शृंखला बनती है। छिपे या हटाए गए बिंदुओं से कोण, वर्ग या अंक नहीं बनते।')}</p>
  </Card>
}
function AdaptiveLog({who,setups}:{who:string;setups:Setup[]}) {
  const {db,save,t,date}=useFlow()
  const [id,setId]=useState(setups[0]?.id)
  const selected=setups.find(s=>s.id===id)??setups[0]
  if(!selected)return <Card title={t('Personal baseline','व्यक्तिगत आधार')}><Empty>{t('Choose a setup first. No diagnosis or filming is required.','पहले व्यवस्था चुनें। निदान या वीडियो आवश्यक नहीं है।')}</Empty></Card>
  const rows=db.adaptive.filter(a=>a.setup===selected.id).sort((a,b)=>a.day.localeCompare(b.day))
  const blocked=Object.entries(selected.view).filter(([,value])=>value!=='visible').map(([k,v])=>k+' · '+v)
  return <Card title={t('Personal baseline','व्यक्तिगत आधार')} action={<Pill warn={!selected.approved}>{selected.approved?t('Agreed','सहमति'):t('Draft','प्रारूप')}</Pill>}>
    <Select label={t('Saved setup','सहेजी गई व्यवस्था')} name="setup" initial={selected.id} choices={setups.map((s,i)=>[s.id,s.task+' · '+date(s.day)+' · #'+(setups.length-i)])} change={setId}/>
    <p>{Object.values(selected.config).join(' · ')}</p><small>{blocked.join(' / ')}</small>
    {selected.approved?<Form key={id+rows.length} button={t('Log witnessed result','पुष्ट परिणाम दर्ज करें')} submit={v=>{
      const cycles=v.cycles?v.cycles.split(/[,\s]+/).map(Number):undefined
      if(cycles?.some(n=>!Number.isFinite(n)||n<=0))return t('Use positive cycle durations separated by commas.','धनात्मक चक्र अवधि अल्पविराम से अलग करें।')
      save({adaptive:[{id:uid(),who,setup:selected.id,day:v.day,unit:selected.config.unit,value:+v.value,assessor:v.assessor,note:v.note,cycles},...db.adaptive]})
    }}>
      <Day/><Input name="value" label={t('Result','परिणाम')+' · '+selected.config.unit} type="number" min={0}/>
      <Input name="assessor" label={t('Assessor','आकलनकर्ता')} initial={db.assessor}/>
      {selected.task===tasks[0]&&<Input name="cycles" label={t('Cycle durations · s','चक्र अवधि · सेकंड')} placeholder="1.2, 1.1, 1.4" required={false}/>}
      <Input name="note" label={t('Observed phases or limitations','देखे गए चरण या सीमाएँ')} wide/>
    </Form>:<Empty>{t('Save an agreed setup before recording a baseline.','आधार दर्ज करने से पहले सहमति वाली व्यवस्था सहेजें।')}</Empty>}
    {rows.map((r,i)=><div key={r.id} className="wf-item"><b>{date(r.day)} · {r.value} {r.unit} {i>0?' · Δ '+round(r.value-rows[0].value):''}</b><p>{r.assessor} · {r.note}</p>{r.cycles&&<small>{r.cycles.length} {t('cycles','चक्र')} · {Math.min(...r.cycles)}–{Math.max(...r.cycles)} s</small>}</div>)}
    {rows.length>0&&<Voice text={t('Latest result ','नवीनतम परिणाम ')+rows.at(-1)!.value+' '+selected.config.unit}/>}
  </Card>
}
export default function Samarth() {
  const {db,t}=useFlow()
  const [who,pick]=useState(db.tickets.find(x=>x.status!=='closed')?.who??db.current)
  const [tab,setTab]=useState('access')
  const setups=db.setups.filter(s=>s.who===who)
  return <>
    <Head eyebrow="Prakhar Samarth" title={t('Access & adaptation','पहुँच और अनुकूलन')}><People selected={who} onPick={pick}/></Head>
    <Tabs value={tab} onSelect={setTab} items={[[ 'access',t('Training access','प्रशिक्षण पहुँच')],['setup',t('Adaptive assessment','अनुकूलित आकलन')]]}/>
    <div className="wf-grid" key={who+tab}>
      {tab==='access'?<>{db.tickets.filter(x=>x.who===who).map(x=><TicketView key={x.id} ticket={x}/>)}<NewTicket who={who}/></>:<>
        <SetupForm key={setups.length} who={who} previous={setups[0]}/><AdaptiveLog key={'log'+setups.length} who={who} setups={setups}/>
      </>}
    </div>
  </>
}

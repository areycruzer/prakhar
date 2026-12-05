import { useState } from 'react'
import { report, round, score, statusName, today, uid, type DB, type Person, type Text } from './model'
import { Card, Day, Empty, Form, Head, Input, Pill, Select, Stat, Tabs, useFlow } from './ui'
import { TicketView } from './Samarth'

export function recommendation(db:DB,p:Person,t:Text) {
  const {series,goal,met,work}=report(db,p)
  const n=series.length
  if(n<2)return t('Needs a second matched observation','समान परिस्थितियों में दूसरा परिणाम चाहिए')
  const recent=series.slice(-3)
  const improving=recent.slice(1).every((s,i)=>p.lower?s.value<recent[i].value:s.value>recent[i].value)
  if(n>=3&&improving&&met)return t('Emerging performance · two consecutive gains and goal reached','उभरता प्रदर्शन · लगातार दो सुधार और लक्ष्य पूरा')
  const delivered=work.reduce((sum,w)=>sum+(w.actual??0),0)
  if(n>=3&&met===false&&goal&&delivered>=goal.minutes&&!improving)return t('Progress review · check conditions and exposure before changing the plan','प्रगति समीक्षा · योजना बदलने से पहले परिस्थिति और अभ्यास जाँचें')
  return met?t('Goal reached · confirm at the next check','लक्ष्य पूरा · अगली जाँच में पुष्टि करें'):t('Change unclear · repeat under matched conditions','बदलाव स्पष्ट नहीं · समान परिस्थिति में दोहराएँ')
}
function Nominee({person:p}:{person:Person}) {
  const {db,t,date,save}=useFlow()
  const {series,protocol,goal,base,last}=report(db,p)
  const reviews=db.reviews.filter(r=>r.who===p.id)
  const ready=series.length>=2
  const actions=['nominate','repeat',...(ready?['invite']:[]),'wait','support','followup']
  const [action,setAction]=useState('nominate')
  return <Card title={p.name} action={<Pill warn={!ready}>{series.length} {t('observations','परिणाम')}</Pill>}>
    <p>{p.sport} · {p.age} · {p.site} · {p.coach}</p>
    <div className="wf-cue">{recommendation(db,p,t)}</div>
    <p>{protocol}</p>
    <div className="wf-list">{series.map(s=><div className="wf-row" key={s.id}><small>{date(s.day)}</small><b>{score(p,s.value)}</b></div>)}</div>
    {goal&&base&&last&&<small>{t('Baseline','आधार')} {score(p,base.value)} · {t('Goal','लक्ष्य')} {p.lower?'≤':'≥'} {score(p,goal.target)} · {t('Due','समय सीमा')} {date(goal.due)}</small>}
    {!ready&&<small>{t('Invitations unlock after two observations with the same setup.','समान व्यवस्था में दो परिणाम के बाद निमंत्रण उपलब्ध होगा।')}</small>}
    <details><summary>{t('Record human review','मानवीय समीक्षा दर्ज करें')}</summary>
      <Form key={reviews.length} button={t('Save review','समीक्षा सहेजें')} submit={v=>{
        if(v.action==='invite'&&(!ready||v.owner.toLowerCase()===p.coach.toLowerCase()))return t('Use a second reviewer and two comparable observations.','दूसरा समीक्षक और दो समान परिणाम आवश्यक हैं।')
        save({reviews:[{id:uid(),who:p.id,action:v.action,owner:v.owner,note:v.note,day:today(),due:v.due,observations:series.map(s=>s.id)},...db.reviews]});setAction('nominate')
      }}>
        <Select label={t('Action','कार्रवाई')} name="action" choices={actions.map(a=>[a,statusName(t,a)])} change={setAction}/>
        <Input label={action==='invite'?t('Second reviewer','दूसरा समीक्षक'):t('Owner','जिम्मेदार व्यक्ति')} name="owner"/>
        <Day name="due" label={t('Follow-up date','अनुवर्ती तारीख')} initial={today(7)} min={today()} future/>
        <Input name="note" label={t('Evidence, reason or outcome','प्रमाण, कारण या परिणाम')} wide/>
      </Form>
    </details>
    {reviews.map(r=><div className="wf-item" key={r.id}><b>{statusName(t,r.action)} · {r.owner}</b><small>{date(r.day)} → {date(r.due)} · {r.observations.length} {t('observations','परिणाम')}</small><p>{r.note}</p></div>)}
  </Card>
}
export default function Officials() {
  const {db,t,date}=useFlow()
  const [tab,setTab]=useState('outcomes')
  const [sport,setSport]=useState('')
  const [coach,setCoach]=useState('')
  const [month,setMonth]=useState('')
  const people=db.people.filter(p=>(!sport||p.sport===sport)&&(!coach||p.coach===coach))
  const rows=people.map(p=>({p,...report(db,p)})).filter(r=>!month||r.goal?.due.startsWith(month))
  const ids=new Set(rows.map(r=>r.p.id))
  const paired=rows.filter(r=>r.retest&&r.base)
  const due=rows.filter(r=>r.goal&&r.goal.due<=today())
  const overdue=due.filter(r=>!r.goal?.reviewed&&r.goal!.due<today())
  const tickets=db.tickets.filter(x=>ids.has(x.who))
  const open=tickets.filter(x=>x.status!=='closed')
  const work=rows.flatMap(r=>r.work)
  const latestReview=rows.map(r=>db.reviews.find(x=>x.who===r.p.id)).filter(r=>r&&r.due<today()&&r.action!=='followup')
  const ratio=(n:number,d:number)=>d?n+'/'+d:'—'
  return <>
    <Head eyebrow={t('Programme office','कार्यक्रम कार्यालय')} title={t('Coverage & development','कवरेज और विकास')}><Pill warn>{t('Partial data · this device','आंशिक डेटा · इस डिवाइस पर')}</Pill></Head>
    <div className="wf-actions">
      <Select name="sport" label={t('Discipline','खेल')} choices={[[ '',t('All sports','सभी खेल')],...new Set(db.people.map(a=>a.sport))]} change={setSport}/>
      <Select name="coach" label={t('Assignment','प्रशिक्षक')} choices={[[ '',t('All coaches','सभी प्रशिक्षक')],...new Set(db.people.map(a=>a.coach))]} change={setCoach}/>
      <Select name="period" label={t('Retest due','पुनः जाँच अवधि')} choices={[[ '',t('All months','सभी महीने')],...new Set(db.goals.map(g=>g.due.slice(0,7)))]} change={setMonth}/>
    </div>
    <Card>
      <div className="wf-stats">
        <Stat label={t('Eligible roster','पात्र सूची')} value={rows.length} sub={t('Local profiles','स्थानीय प्रोफ़ाइल')}/>
        <Stat label={t('Matched retests','तुलनीय पुनः जाँच')} value={ratio(paired.length,rows.length)} sub={rows.length-paired.length+' '+t('missing','बाकी')}/>
        <Stat label={t('Goals met','लक्ष्य पूरे')} value={ratio(paired.filter(r=>r.met).length,paired.length)} sub={t('Of matched retests','तुलनीय पुनः जाँच में')}/>
        <Stat label={t('Reviews done','पूर्ण समीक्षा')} value={ratio(due.filter(r=>r.goal?.reviewed).length,due.length)} sub={overdue.length+' '+t('overdue','देरी')}/>
        <Stat label={t('Open access cases','खुले पहुँच मामले')} value={open.length} sub={open.filter(x=>x.due<today()).length+' '+t('overdue','देरी')}/>
      </div>
      <small>{t('Current plans and individual goals. No site sync or adjusted coach ratings. Small groups cannot support reliable comparisons.','वर्तमान योजना और व्यक्तिगत लक्ष्य। केंद्र सिंक या समायोजित रेटिंग उपलब्ध नहीं। छोटे समूहों की तुलना विश्वसनीय नहीं है।')}</small>
    </Card>
    <Tabs value={tab} onSelect={setTab} items={[[ 'outcomes',t('Coach outcomes','प्रशिक्षक परिणाम')],['talent',t('Talent review','प्रतिभा समीक्षा')],['access',t('Access requests','पहुँच अनुरोध')]]}/>
    {tab==='talent'&&<p>{t('These rules suggest a closer look. Human reviewers decide the next action. Invitations are local notes only.','ये नियम समीक्षा के सुझाव देते हैं। अगला कदम समीक्षक तय करते हैं। निमंत्रण केवल स्थानीय अभिलेख है।')}</p>}
    {!rows.length?<Empty>{t('No profiles match these filters.','इन विकल्पों से कोई प्रोफ़ाइल नहीं मिली।')}</Empty>:<div className="wf-grid">
      {tab==='talent'?rows.map(r=><Nominee key={r.p.id} person={r.p}/>):tab==='access'?
        tickets.length?tickets.map(ticket=><TicketView office key={ticket.id} ticket={ticket}/>):<Empty>{t('No access requests in this group.','इस समूह में कोई पहुँच अनुरोध नहीं है।')}</Empty>:<>
        <Card title={t('Goal changes','लक्ष्य में बदलाव')}>
          {rows.map(r=><article key={r.p.id} className="wf-item">
            <div className="wf-row"><b>{r.p.name} · {r.p.sport}</b><Pill warn={!r.met}>{r.met===undefined?t('Retest missing','पुनः जाँच बाकी'):r.met?t('Met','पूरा'):t('Open','बाकी')}</Pill></div>
            <p>{r.p.coach} · {r.p.metric}</p>
            {r.goal&&r.base?<><strong>{score(r.p,r.base.value)} → {r.retest?score(r.p,r.retest.value):'—'}</strong>
              <small>{t('Goal','लक्ष्य')} {r.p.lower?'≤':'≥'} {score(r.p,r.goal.target)} {r.retest&&' · Δ '+round(r.retest.value-r.base.value)+' '+r.p.unit}</small></>:<p>{t('No active plan','कोई सक्रिय योजना नहीं')}</p>}
          </article>)}
        </Card>
        <Card title={t('Working conditions','प्रशिक्षण की परिस्थितियाँ')}>
          <div className="wf-stats"><Stat label={t('Logged minutes','दर्ज मिनट')} value={work.some(x=>x.actual!=null)?work.reduce((n,x)=>n+(x.actual??0),0):'—'} sub={work.filter(x=>x.actual===undefined).length+' '+t('unknown durations','अज्ञात अवधि')}/><Stat label={t('Lost opportunities','छूटे अवसर')} value={tickets.length?tickets.reduce((n,x)=>n+x.planned-x.accessible,0):'—'} sub={t('Reported sessions','दर्ज सत्र')}/></div>
          <h2>{t('Follow-up queue','अनुवर्ती सूची')}</h2>
          {overdue.map(r=><div className="wf-item" key={r.p.id}><b>{r.p.name} · {r.goal!.coach}</b><p>{r.retest?t('Review result','परिणाम जाँचें'):t('Arrange retest','पुनः जाँच तय करें')} · {date(r.goal!.due)}</p></div>)}
          {open.map(x=><div key={x.id} className="wf-item"><b>{x.id} · {x.owner}</b><p>{statusName(t,x.status)} · {date(x.due)}</p></div>)}
          {latestReview.map(r=>r&&<div className="wf-item" key={r.id}><b>{r.owner} · {statusName(t,r.action)}</b><p>{date(r.due)} · {r.note}</p></div>)}
          {!overdue.length&&!open.length&&!latestReview.length&&<Empty>{t('No outstanding actions in this view.','इस सूची में कोई कार्रवाई बाकी नहीं है।')}</Empty>}
          <small>{t('Use Talent review to assign support, a reviewer and a follow-up date.','सहायता, समीक्षक और तारीख के लिए प्रतिभा समीक्षा खोलें।')}</small>
        </Card>
      </>}
    </div>}
  </>
}

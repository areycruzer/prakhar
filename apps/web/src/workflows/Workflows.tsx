import { useEffect, useState } from 'react'
import { seed, type DB, type Lang, type Text } from './model'
import { Card, Form, Head, Input, Stat, Voice, WorkflowContext, displayDate, useFlow } from './ui'
import Season from './Season'
import Fitness from './Fitness'
import Samarth from './Samarth'
import Officials from './Officials'
import './workflows.css'

export const WORKFLOW_KEY='prakhar.workflows.v1'
function load() {
  try {
    const raw=localStorage.getItem(WORKFLOW_KEY)
    if(!raw)return {data:seed(),problem:false}
    const data=JSON.parse(raw) as DB
    const template=seed()
    if(!data?.people?.some(p=>p.id===data.current)||Object.entries(template).some(([k,v])=>Array.isArray(v)&&!Array.isArray(data[k as keyof DB])))throw Error()
    return {data,problem:false}
  } catch {return {data:seed(),problem:true}}
}
function Settings() {
  const {db,t,save}=useFlow()
  const options:[keyof Pick<DB,'large'|'contrast'|'spoken'>,string][]=[
    ['large',t('Larger training controls','बड़े नियंत्रण')],['contrast',t('High contrast in registers','अधिक कंट्रास्ट')],['spoken',t('Offer on-device speech','डिवाइस पर आवाज़ का विकल्प')]
  ]
  return <>
    <Head eyebrow={t('Local preferences','स्थानीय विकल्प')} title={t('Settings','सेटिंग्स')}/>
    <div className="wf-grid">
      <Card title={t('Reading and interaction','पढ़ना और नियंत्रण')}>
        {options.map(([k,label])=><label className="wf-check wf-item" key={k}><input type="checkbox" checked={db[k]} onChange={e=>save({[k]:e.target.checked})}/>{label}</label>)}
        <p>{t('Use the language switch at the top of the app for Hindi or English. Speech uses installed local voices only.','हिंदी या अंग्रेज़ी के लिए ऊपर भाषा बदलें। केवल डिवाइस पर मौजूद आवाज़ें इस्तेमाल होती हैं।')}</p>
        <Voice text={t('Your next assessment is ready for review.','आपका अगला आकलन समीक्षा के लिए तैयार है।')}/>
      </Card>
      <Card title={t('Register defaults','रजिस्टर के मूल विकल्प')}><Form button={t('Save defaults','विकल्प सहेजें')} submit={v=>{save({site:v.site,assessor:v.assessor})}}>
        <Input label={t('Centre','केंद्र')} name="site" initial={db.site}/><Input label={t('Assessor','आकलनकर्ता')} name="assessor" initial={db.assessor}/>
      </Form><p>{t('Applies to new profiles and assessments. Saved records retain their original context.','नई प्रोफ़ाइल और आकलन पर लागू। पुराने अभिलेख यथावत रहेंगे।')}</p></Card>
      <Card wide title={t('Data on this device','इस डिवाइस के अभिलेख')}>
        <div className="wf-stats"><Stat label={t('Profiles','प्रोफ़ाइल')} value={db.people.length}/><Stat label={t('Observations','परिणाम')} value={db.sessions.length}/><Stat label={t('Access requests','पहुँच अनुरोध')} value={db.tickets.length}/></div>
        <p>{t('This demo uses browser storage. Clearing site data removes local changes. No staff sign-in, protected backup or remote delivery is active here. Use fictional details only.','यह डेमो ब्राउज़र में डेटा रखता है। साइट डेटा हटाने से स्थानीय बदलाव मिट जाते हैं। यहाँ लॉगिन, सुरक्षित बैकअप या दूरस्थ सेवा सक्रिय नहीं है। केवल काल्पनिक विवरण दर्ज करें।')}</p>
        {db.lastSaved&&<small>{t('Last saved','अंतिम बार सहेजा गया')} · {new Date(db.lastSaved).toLocaleString()}</small>}
      </Card>
    </div>
  </>
}
export default function Workflows({page,language}:{page:string;language:Lang}) {
  const [state,setState]=useState(load)
  const [notice,setNotice]=useState('')
  const db=state.data
  const t:Text=(en,hi)=>language==='hi'?hi:en
  const p=db.people.find(a=>a.id===db.current)??db.people[0]
  useEffect(()=>{
    function reload(e:StorageEvent){if(e.key===WORKFLOW_KEY)setState(load())}
    window.addEventListener('storage',reload)
    return ()=>window.removeEventListener('storage',reload)
  },[])
  useEffect(()=>{
    if(!notice)return
    const id=window.setTimeout(()=>setNotice(''),3000)
    return ()=>window.clearTimeout(id)
  },[notice])
  function save(patch:Partial<DB>,message=t('Saved on this device','इस डिवाइस पर सहेजा गया')) {
    const next={...db,...patch,lastSaved:new Date().toISOString()}
    let problem=state.problem
    if(!problem){
      try {localStorage.setItem(WORKFLOW_KEY,JSON.stringify(next))}
      catch {problem=true}
    }
    setState({data:next,problem})
    if(!problem){
      setNotice(message)
      window.dispatchEvent(new CustomEvent('prakhar:workflow-update',{detail:{updatedAt:next.lastSaved}}))
    }
    return !problem
  }
  return <WorkflowContext.Provider value={{db,p,t,lang:language,save,date:displayDate(language)}}>
    <div className={'wf-root'+(db.large?' wf-large':'')+(db.contrast?' wf-contrast':'')} lang={language} key={page}>
      {state.problem&&<p role="alert" className="wf-warn">{t('Saved data is unavailable. Changes last only in this open view.','सहेजा डेटा उपलब्ध नहीं है। बदलाव केवल इस खुले पृष्ठ पर रहेंगे।')}</p>}
      {page==='fitness'?<Fitness/>:page==='samarth'?<Samarth/>:page==='officials'?<Officials/>:page==='settings'?<Settings/>:<Season coach={page==='coach'}/>}
      <footer>{t('Demo roster · Fictional records · Local device only','डेमो सूची · काल्पनिक अभिलेख · केवल इस डिवाइस पर')}</footer>
      <div role="status" className={notice?'wf-toast':''}>{notice}</div>
    </div>
  </WorkflowContext.Provider>
}

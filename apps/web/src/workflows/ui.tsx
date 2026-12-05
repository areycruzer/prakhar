import { createContext, useContext, useEffect, useState, type FormEvent, type ReactNode } from 'react'
import { showDate, today, type DB, type Fields, type Lang, type Person, type Text } from './model'

type ContextData = {db:DB;p:Person;t:Text;lang:Lang; save:(patch:Partial<DB>,message?:string)=>boolean;date:(d:string)=>string}
export const WorkflowContext=createContext<ContextData>(null!)
export const useFlow=()=>useContext(WorkflowContext)
export const formValues=(e:FormEvent<HTMLFormElement>)=>{
  e.preventDefault()
  const bag:Fields={}
  new FormData(e.currentTarget).forEach((v,k)=>{bag[k]=String(v).trim()})
  return bag
}
export const Head=({title,eyebrow,children}:{title:string;eyebrow:string;children?:ReactNode})=>
  <header className="wf-head"><div><small>{eyebrow}</small><h1>{title}</h1></div>{children}</header>
export const Card=({title,children,action,wide=false}:{title?:string;children:ReactNode;action?:ReactNode;wide?:boolean})=>
  <section className={'wf-card'+(wide?' wf-full':'')}>{title&&<div className="wf-row wf-card-heading"><h2>{title}</h2>{action}</div>}{children}</section>
export function People({selected,onPick}:{selected?:string;onPick?:(who:string)=>void}) {
  const {db,t,save}=useFlow()
  return <label className="wf-picker"><span>{t('Athlete','खिलाड़ी')}</span><select value={selected??db.current} onChange={e=>onPick?onPick(e.target.value):save({current:e.target.value},'')}>{db.people.map(a=><option key={a.id} value={a.id}>{a.name} · {a.sport}</option>)}</select></label>
}
export function Input({label,name,initial='',type='text',min,max,step,required=true,placeholder,wide=false,readOnly=false}:{label:string;name:string;initial?:string|number;type?:string;min?:string|number;max?:string|number;step?:string|number;required?:boolean;placeholder?:string;wide?:boolean;readOnly?:boolean}) {
  return <label className={wide?'wf-full':''}><span>{label}{!required?' *':''}</span><input name={name} type={type} defaultValue={initial} required={required} readOnly={readOnly} min={min} max={max} maxLength={400} pattern={type==='text'?'.*\\S.*':undefined} placeholder={placeholder} step={type==='number'?step??'any':undefined}/></label>
}
export function Day({initial=today(),name='day',label,future=false,min}:{initial?:string;name?:string;label?:string;future?:boolean;min?:string}) {
  const {t}=useFlow()
  return <Input name={name} type="date" label={label??t('Date','तारीख')} initial={initial} max={future?undefined:today()} min={min}/>
}
export const Select=({label,name,choices,initial,change}:{label:string;name:string;choices:(string|[string,string])[];initial?:string;change?:(s:string)=>void})=>
  <label><span>{label}</span><select name={name} defaultValue={initial} onChange={e=>change?.(e.target.value)}>{choices.map(x=>{const [k,v]=typeof x==='string'?[x,x]:x;return <option key={k} value={k}>{v}</option>})}</select></label>
export function Form({children,submit,button,cancel}:{children:ReactNode;submit:(v:Fields)=>string|void;button:string;cancel?:()=>void}) {
  const {t}=useFlow()
  const [error,setError]=useState('')
  return <form className="wf-form" onSubmit={e=>{
    const form=e.currentTarget
    const error=submit(formValues(e))
    setError(error||'')
    if(!error) {const details=form.closest('details');if(details) details.open=false}
  }}>
    {children}
    {error&&<p role="alert" className="wf-full wf-warn">{error}</p>}
    <div className="wf-actions wf-full"><button className="wf-primary" type="submit">{button}</button>{cancel&&<button type="button" onClick={cancel}>{t('Cancel','रद्द करें')}</button>}</div>
  </form>
}
export function Tabs({items,value,onSelect}:{items:[string,string][];value:string;onSelect:(id:string)=>void}) {
  return <div className="wf-tabs">{items.map(([id,name])=><button key={id} aria-pressed={id===value} onClick={()=>onSelect(id)}>{name}</button>)}</div>
}
export const Stat=({label,value,sub}:{label:string;value:ReactNode;sub?:string})=><div className="wf-stat"><span>{label}</span><strong>{value}</strong>{sub&&<small>{sub}</small>}</div>
export const Empty=({children}:{children:ReactNode})=><p className="wf-empty">{children}</p>
export const Pill=({children,warn=false}:{children:ReactNode;warn?:boolean})=><span className={'wf-pill'+(warn?' wf-warn':'')}>{children}</span>
export function Voice({text}:{text:string}) {
  const {t,lang,db}=useFlow()
  const [voice,setVoice]=useState<SpeechSynthesisVoice>()
  const [playing,setPlaying]=useState(false)
  const [failed,setFailed]=useState(false)
  useEffect(()=>{
    const api=window.speechSynthesis
    if(!api) return
    const update=()=>setVoice(api.getVoices().find(v=>v.localService && v.lang.toLowerCase().split(/[-_]/)[0]===lang))
    update()
    api.addEventListener('voiceschanged',update)
    return ()=>api.removeEventListener('voiceschanged',update)
  },[lang])
  useEffect(()=>{
    setPlaying(false); setFailed(false)
    return ()=>window.speechSynthesis?.cancel()
  },[text,lang,db.spoken])
  if(!db.spoken) return null
  if(!voice || failed || typeof window.SpeechSynthesisUtterance==='undefined') return <small>{t('No local English voice available. Read the summary above.','स्थानीय हिंदी आवाज़ उपलब्ध नहीं है। ऊपर सारांश पढ़ें।')}</small>
  return <button type="button" onClick={()=>{
    const api=window.speechSynthesis
    api.cancel()
    if(playing){setPlaying(false);return}
    const u=new SpeechSynthesisUtterance(text)
    u.voice=voice;u.lang=voice.lang;u.onend=()=>setPlaying(false)
    u.onerror=e=>{setPlaying(false);if(!['interrupted','canceled'].includes(e.error))setFailed(true)}
    setPlaying(true);api.speak(u)
  }}>{playing?t('Stop audio','आवाज़ रोकें'):t('Listen on device','डिवाइस पर सुनें')}</button>
}
export const displayDate=(lang:Lang)=>(day:string)=>showDate(day,lang)

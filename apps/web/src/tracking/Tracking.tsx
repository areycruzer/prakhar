import { useEffect, useRef, useState } from 'react'
import { Film, Upload } from 'lucide-react'
import type { Evidence } from './evidence'
import { readEvidence } from './evidence'
import './tracking.css'

const fixture:Evidence={
  schema:'prakhar.geometry.v1',benchmark:'unverified',review_required:true,checkpoint_revision:'0'.repeat(40),width_px:960,height_px:540,
  frames:Array.from({length:20},(_,frame)=>({frame,timestamp_ms:frame*50,observations:[
    {track_id:1,label:'person',bbox_xyxy_px:[95+frame*12,230-frame*2,160+frame*12,365-frame*2],confidence:.91},
    {track_id:2,label:'person',bbox_xyxy_px:[670-frame*8,120+frame*2,715-frame*8,252+frame*2],confidence:.89},
    ...(frame>10&&frame<14?[]:[{track_id:3,label:'sports ball' as const,bbox_xyxy_px:[133+frame*19,260-frame*3,150+frame*19,277-frame*3] as [number,number,number,number],confidence:.68}]),
  ]})),
}
export default function Tracking(){
  const [record,setRecord]=useState(fixture)
  const [example,setExample]=useState(true)
  const [index,setIndex]=useState(0)
  const [notice,setNotice]=useState('')
  const [url,setUrl]=useState('')
  const [size,setSize]=useState<{w:number;h:number}|null>(null)
  const [confirmed,setConfirmed]=useState(false)
  const vid=useRef<HTMLVideoElement>(null)
  useEffect(()=>()=>{if(url)URL.revokeObjectURL(url)},[url])
  const frame=record.frames[index]
  const match=!!url&&confirmed&&size?.w===record.width_px&&size?.h===record.height_px
  useEffect(()=>{if(match&&vid.current)vid.current.currentTime=frame.timestamp_ms/1000},[match,frame])
  async function load(file:File){
    if(file.size>4_000_000){setNotice('The geometry file exceeds 4 MB.');return}
    try{const parsed=readEvidence(await file.text());setRecord(parsed);setIndex(0);setExample(false);setConfirmed(false);setNotice('Loaded observations. Inspect source identity before overlaying a clip.')}
    catch(e){setNotice(e instanceof Error?e.message:'Could not read evidence.')}
  }
  return <section className="trk"><div className="page-intro"><div><div className="eyebrow">SPORT VIDEO</div><h1>Tracking review</h1><p>Inspect laptop analysis frame by frame. Review identities and missing ball positions.</p></div></div>
    <div className="trk-commands"><label><Upload size={17}/> Load geometry JSON<input type="file" accept=".json,application/json" onChange={e=>{const file=e.target.files?.[0];if(file)void load(file);e.target.value=''}}/></label>
      <label><Film size={17}/> Link source clip<input type="file" accept="video/*" onChange={e=>{const file=e.target.files?.[0];if(file){setUrl(URL.createObjectURL(file));setSize(null);setConfirmed(false)}e.target.value=''}}/></label>
      <button onClick={()=>{setRecord(fixture);setIndex(0);setUrl('');setExample(true);setConfirmed(false);setNotice('Synthetic example loaded.')}}>Reset example</button></div>
    {url&&<label className="trk-check"><input type="checkbox" checked={confirmed} onChange={e=>setConfirmed(e.target.checked)}/> I selected the same recording used to produce this geometry</label>}
    {url&&size&&!match&&<p className="trk-state">The overlay becomes available when the clip identity is confirmed and source dimensions match.</p>}
    <div className="trk-layout"><div className="trk-film">
      <div className="trk-view" style={{aspectRatio:record.width_px+'/'+record.height_px}}>
        {url&&<video ref={vid} muted playsInline src={url} style={{visibility:match?'visible':'hidden'}} onLoadedMetadata={e=>{setSize({w:e.currentTarget.videoWidth,h:e.currentTarget.videoHeight})}} onError={()=>setNotice('This browser could not read the local clip.')}/>}
        <svg viewBox={`0 0 ${record.width_px} ${record.height_px}`} role="img" aria-label="Source-pixel detection boxes">
          {!match&&<rect x="1" y="1" width={record.width_px-2} height={record.height_px-2} fill="#20362e" stroke="#466759" strokeWidth="2"/>}
          {frame.observations.map((o,i)=>{const [x,y,r,b]=o.bbox_xyxy_px;const color=o.label==='person'?'#c6f590':'#f5ca86';return <g key={o.track_id+'-'+i}>
            <rect x={x} y={y} width={r-x} height={b-y} fill="none" stroke={color} strokeWidth={record.width_px*.003}/>
            <text x={x} y={Math.max(y-6,14)} fill={color} fontSize={Math.max(13,record.width_px*.016)}>{o.label} {o.track_id}</text>
          </g>})}
        </svg>
      </div><div className="trk-transport"><input type="range" aria-label="Review frame" min="0" max={record.frames.length-1} value={index} onChange={e=>setIndex(Number(e.target.value))}/><b>{(frame.timestamp_ms/1000).toFixed(3)} s</b></div></div>
      <div className="trk-evidence"><h2>{example?'Synthetic fixture':'Imported geometry'}</h2><p>Frame {frame.frame} · {frame.observations.length} proposals</p>
      {frame.observations.map((o,i)=><div key={o.track_id+'-'+i}><b>{o.label} {o.track_id}</b><span>{Math.round(o.confidence*100)}% confidence</span></div>)}
      {!frame.observations.length&&<p>No visible proposals at this frame.</p>}
      <small>Bounding boxes are review evidence. Track IDs have no link to athlete identities.</small></div>
    </div>{notice&&<p role="status" className="trk-state">{notice}</p>}
  </section>
}

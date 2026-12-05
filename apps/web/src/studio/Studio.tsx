import { lazy, Suspense, useEffect, useMemo, useRef, useState } from 'react'
import { Aperture, Camera, CircleStop, Film, GitCompareArrows, Play, Pause, Save, ScanLine, Upload, Box, X } from 'lucide-react'
import Dexie from 'dexie'
import type { PoseLandmarker } from '@mediapipe/tasks-vision'
import { connections, countReps, demoPose, kneeAngle, phaseAlignment } from './motion'
import type { Point, Sample } from './motion'
import './studio.css'

const Twin = lazy(()=>import('./Twin'))
const empty: Point[]=[]
type Source = 'demo' | 'camera' | 'file'
type Mode = 'overlay' | 'ghost' | 'twin'
const db=new Dexie('prakhar-studio')
db.version(1).stores({sessions:'id, savedAt'})
type Saved = {id:string; savedAt:string; label:string; samples:Sample[]; width:number; height:number; source:Source}
const sessions=db.table<Saved>('sessions')
const asset=(name:string)=>new URL('./vision/'+name,document.baseURI).href
const syntheticSamples:Sample[]=Array.from({length:25},(_,i)=>({time:i/24*1.2,points:demoPose(i/24)}))
const syntheticReference:Sample[]=Array.from({length:25},(_,i)=>({time:i/24*.95,points:demoPose(i/24,true)}))

function drawPose(ctx:CanvasRenderingContext2D,points:Point[],color:string,dashed:boolean){
  const {width,height}=ctx.canvas
  ctx.lineWidth=Math.max(2,width*.003)
  ctx.strokeStyle=color
  ctx.fillStyle=color
  ctx.setLineDash(dashed?[7,5]:[])
  ctx.beginPath()
  for(const [a,b] of connections){
    if(!points[a]||!points[b]||(points[a].visibility??1)<.55||(points[b].visibility??1)<.55)continue
    ctx.moveTo(points[a].x*width,points[a].y*height)
    ctx.lineTo(points[b].x*width,points[b].y*height)
  }
  ctx.stroke()
  ctx.setLineDash([])
  for(const p of points){
    if((p.visibility??1)<.55)continue
    ctx.beginPath();ctx.arc(p.x*width,p.y*height,Math.max(3,width*.0048),0,Math.PI*2);ctx.fill()
  }
}

export default function Studio(){
  const [source,setSource]=useState<Source>('demo')
  const [mode,setMode]=useState<Mode>('overlay')
  const [clock,setClock]=useState<'phase'|'time'>('phase')
  const [status,setStatus]=useState('Illustration ready')
  const [load,setLoad]=useState<'idle'|'loading'|'ready'|'error'>('idle')
  const [engine,setEngine]=useState<'lite'|'full'>('full')
  const [analyzing,setAnalyzing]=useState(false)
  const [playing,setPlaying]=useState(false)
  const [recording,setRecording]=useState(false)
  const [fileName,setFileName]=useState('')
  const [duration,setDuration]=useState(0)
  const [cursor,setCursor]=useState(0)
  const [recorded,setRecorded]=useState<Sample[]>([])
  const [reference,setReference]=useState<Sample[]>([])
  const [saved,setSaved]=useState<Saved[]>([])
  const [dimensions,setDimensions]=useState({width:960,height:540})
  const [decoded,setDecoded]=useState<number|null>(null)
  const [replay,setReplay]=useState(false)
  const video=useRef<HTMLVideoElement>(null)
  const preview=useRef<HTMLCanvasElement>(null)
  const stream=useRef<MediaStream|null>(null)
  const model=useRef<PoseLandmarker|null>(null)
  const localFile=useRef<File|null>(null)
  const objectUrl=useRef('')
  const recorder=useRef<MediaRecorder|null>(null)
  const lastTime=useRef(-1)
  const mounted=useRef(false)
  const sourceRequest=useRef(0)
  const analysisRequest=useRef(0)
  const active=useRef<Sample[]>([])
  const fileInput=useRef<HTMLInputElement>(null)
  const latest=source==='demo'?syntheticSamples:recorded
  const current=latest.length?latest.reduce((a,b)=>Math.abs(b.time-cursor)<Math.abs(a.time-cursor)?b:a):undefined
  const ghost=source==='demo'?syntheticReference:reference
  const eligibleForAlignment=latest.length>2&&ghost.length>2&&latest.length<=160&&ghost.length<=160
  const alignment=useMemo(()=>eligibleForAlignment?phaseAlignment(
    latest.map(s=>kneeAngle(s.points,dimensions.width,dimensions.height)??NaN),
    ghost.map(s=>kneeAngle(s.points,dimensions.width,dimensions.height)??NaN)):[],[latest,ghost,dimensions,eligibleForAlignment])
  const match=current&&mode==='ghost'&&clock==='phase'?alignment.find(([a])=>a===latest.indexOf(current)):undefined
  const other=match?ghost[match[1]]:ghost.length?ghost.reduce((a,b)=>Math.abs(b.time-cursor)<Math.abs(a.time-cursor)?b:a):undefined
  const angles=useMemo(()=>latest.map(s=>kneeAngle(s.points,dimensions.width,dimensions.height)),[latest,dimensions])
  const flex=current?kneeAngle(current.points,dimensions.width,dimensions.height):null
  const reps=countReps(angles)
  const maxTime=source==='demo'?1.2:Math.max(duration,latest.at(-1)?.time??0,1)
  const refresh=async()=>setSaved(await sessions.orderBy('savedAt').reverse().limit(10).toArray())

  useEffect(()=>{
    mounted.current=true
    void refresh().catch(()=>{})
    return ()=>{
      mounted.current=false
      sourceRequest.current++
      analysisRequest.current++
      stream.current?.getTracks().forEach(t=>t.stop())
      if(recorder.current?.state==='recording')recorder.current.stop()
      model.current?.close()
      if(objectUrl.current)URL.revokeObjectURL(objectUrl.current)
    }
  },[])
  useEffect(()=>{
    if(video.current&&stream.current&&source==='camera'){
      video.current.srcObject=stream.current
      void video.current.play().catch(()=>setStatus('Tap play in the video to start the camera preview.'))
    }
  },[source])
  useEffect(()=>{
    const canvas=preview.current,ctx=canvas?.getContext('2d')
    if(!canvas||!ctx)return
    ctx.clearRect(0,0,canvas.width,canvas.height)
    if(source==='demo'||replay){
      ctx.fillStyle='#142720';ctx.fillRect(0,0,canvas.width,canvas.height)
      ctx.strokeStyle='#355249';ctx.lineWidth=2
      for(let i=0;i<7;i++){ctx.beginPath();ctx.moveTo(0,canvas.height*(.61+i*.065));ctx.lineTo(canvas.width,canvas.height*(.61+i*.065));ctx.stroke()}
    }
    if(mode==='ghost'&&other)drawPose(ctx,other.points,'#71d7e9',true)
    if(current)drawPose(ctx,current.points,'#c2fa88',false)
  },[current,mode,other,source,replay,dimensions])
  useEffect(()=>{
    if(!playing||(source!=='demo'&&!replay))return
    const id=window.setInterval(()=>setCursor(t=>(t+.035)%maxTime),35)
    return ()=>clearInterval(id)
  },[playing,source,maxTime,replay])
  useEffect(()=>{
    if(!analyzing||load!=='ready'||source==='demo'||replay)return
    let request=0,previous=-1,nextAt=0
    const tick=(now:number)=>{
      const v=video.current
      if(v&&model.current&&v.readyState>=2&&v.videoWidth>0&&now>=nextAt&&Math.abs(previous-v.currentTime)>.005){
        previous=v.currentTime;nextAt=now+85
        try{
          const inferenceTime=Math.max(now,lastTime.current+.1)
          lastTime.current=inferenceTime
          const res=model.current.detectForVideo(v,inferenceTime)
          const point:Sample={time:v.currentTime,points:res.landmarks[0]??[],world:res.worldLandmarks[0]}
          // Playback can seek backwards. Keep a bounded timeline of observed source samples.
          const old=active.current
          active.current=[...old.filter(sample=>Math.abs(sample.time-point.time)>.035),point].sort((a,b)=>a.time-b.time).slice(-3600)
          setRecorded(active.current);setCursor(point.time)
        }catch(error){setStatus(error instanceof Error?error.message:'Pose analysis stopped');setAnalyzing(false)}
      }
      request=requestAnimationFrame(tick)
    }
    request=requestAnimationFrame(tick)
    return ()=>cancelAnimationFrame(request)
  },[analyzing,load,source,replay])

  function resetInput(){
    sourceRequest.current++
    setAnalyzing(false);setPlaying(false);setReplay(false)
    if(recorder.current?.state==='recording'){recorder.current.onstop=null;recorder.current.stop()}
    setRecording(false)
    stream.current?.getTracks().forEach(track=>track.stop());stream.current=null
    if(video.current)video.current.srcObject=null
    if(objectUrl.current)URL.revokeObjectURL(objectUrl.current)
    objectUrl.current='';localFile.current=null
    active.current=[];setRecorded([]);setCursor(0);setDuration(0);setDecoded(null)
  }
  async function openCamera(){
    resetInput()
    const request=sourceRequest.current
    if(!navigator.mediaDevices?.getUserMedia){setStatus('Camera requires HTTPS or localhost. Upload a local clip to continue.');return}
    try{
      const incoming=await navigator.mediaDevices.getUserMedia({video:{facingMode:{ideal:'environment'},width:{ideal:1280},height:{ideal:720}},audio:false})
      if(!mounted.current||sourceRequest.current!==request){incoming.getTracks().forEach(track=>track.stop());return}
      stream.current=incoming
      if(video.current&&source==='camera'){video.current.srcObject=incoming;await video.current.play()}
      setSource('camera');setFileName('');setStatus('Camera running locally. Enable pose to start observation.')
    }catch(error){setStatus(error instanceof Error?error.message:'Camera unavailable')}
  }
  function openFile(file:File){
    resetInput()
    localFile.current=file
    objectUrl.current=URL.createObjectURL(file)
    setFileName(file.name);setSource('file');setStatus('Clip loaded on this device.')
    if(video.current&&source==='file'&&fileName===file.name){video.current.src=objectUrl.current;video.current.load()}
  }
  async function startPose(){
    if(load==='loading')return
    if(load==='ready'){setAnalyzing(v=>!v);return}
    const request=++analysisRequest.current
    setLoad('loading');setStatus('Preparing the local pose model…')
    try{
      const { FilesetResolver, PoseLandmarker }=await import('@mediapipe/tasks-vision')
      const selected=await PoseLandmarker.createFromOptions(await FilesetResolver.forVisionTasks(asset('').replace(/\/$/,'')),{
        runningMode:'VIDEO',numPoses:1,baseOptions:{modelAssetPath:asset('pose_landmarker_'+engine+'.task'),delegate:'CPU'},
      })
      if(!mounted.current||request!==analysisRequest.current){selected.close();return}
      model.current?.close();model.current=selected
      setLoad('ready');setAnalyzing(true);setStatus('Local pose active. Joint estimates need coach review.')
    }catch(error){setLoad('error');setStatus('Could not load local pose. Prepare the vision pack or use manual playback. '+(error instanceof Error?error.message:''))}
  }
  function startRecording(){
    if(recorder.current?.state==='recording'){recorder.current.stop();setRecording(false);return}
    if(!stream.current||!window.MediaRecorder){setStatus('Recording is unavailable on this browser. Live preview and file import stay available.');return}
    try{
      const helper=new MediaRecorder(stream.current)
      const chunks:Blob[]=[]
      helper.ondataavailable=e=>{if(e.data.size)chunks.push(e.data)}
      helper.onstop=()=>{if(mounted.current&&chunks.length)openFile(new File(chunks,'Local session.'+(helper.mimeType.includes('mp4')?'mp4':'webm'),{type:helper.mimeType}))}
      helper.start()
      recorder.current=helper;setRecording(true);setStatus('Recording camera video locally.')
    }catch(error){setStatus(error instanceof Error?error.message:'Recording failed')}
  }
  async function inspectSample(){
    const file=localFile.current
    if(!file)return
    setDecoded(null)
    try{
      const {Input,BlobSource,ALL_FORMATS,VideoSampleSink}=await import('mediabunny')
      const input=new Input({source:new BlobSource(file),formats:ALL_FORMATS})
      try{
        const track=await input.getPrimaryVideoTrack()
        if(!track||!await track.canDecode())throw Error('Video codec cannot be decoded with WebCodecs.')
        const frame=await new VideoSampleSink(track).getSample(cursor)
        if(!frame)throw Error('No frame at this source time.')
        try{setDecoded(frame.timestamp);setStatus('Frame inspected with Mediabunny.')}finally{frame.close()}
      }finally{input.dispose()}
    }catch(error){setStatus(error instanceof Error?error.message:'Frame inspection unavailable.')}
  }
  const save=async()=>{
    if(!latest.length){setStatus('Capture visible samples before saving a track.');return}
    try{
      await sessions.put({id:crypto.randomUUID(),savedAt:new Date().toISOString(),label:source==='demo'?'Synthetic badminton drill':fileName||'Camera session',samples:latest,...dimensions,source})
      await refresh()
      setStatus('Pose track saved locally. No source footage was retained.')
    }catch(error){setStatus(error instanceof Error?error.message:'Could not save the track')}
  }
  const openSaved=(entry:Saved)=>{
    resetInput();setSource('file');setReplay(true);active.current=entry.samples;setRecorded(entry.samples)
    setFileName(entry.label);setDimensions({width:entry.width,height:entry.height})
    setStatus('Saved pose observations. Capture footage is required for source-frame evidence.')
  }
  const pickDemo=()=>{resetInput();setSource('demo');setDimensions({width:960,height:540});setStatus('Illustration ready')}

  return <div className="studio">
    <div className="page-intro"><div><div className="eyebrow">CAMERA &amp; REPLAY</div><h1>Performance studio</h1><p>Inspect movement, time and source observations.</p></div></div>
    <div className="studio-tools">
      <button onClick={pickDemo}><Aperture size={17}/> Illustration</button>
      <button onClick={()=>void openCamera()}><Camera size={17}/> Live camera</button>
      <button onClick={()=>fileInput.current?.click()}><Upload size={17}/> Import clip</button>
      <input type="file" accept="video/*" ref={fileInput} hidden onChange={e=>{const f=e.target.files?.[0];if(f)openFile(f);e.target.value=''}}/>
      {source==='camera'&&<button onClick={startRecording}>{recording?<CircleStop size={17}/>:<Film size={17}/>} {recording?'Stop recording':'Record locally'}</button>}
      {source!=='demo'&&<button onClick={pickDemo}><X size={17}/> Close source</button>}
    </div>
    <div className="studio-layout">
      <section className="studio-view">
        <div className="studio-view-head"><span><span className="status-light"/> {source==='demo'?'SYNTHETIC MOVEMENT':replay?'SAVED TRACK':source==='camera'?'LOCAL CAMERA':'LOCAL CLIP'}</span><div>
          {(['overlay','ghost','twin'] as const).map((s,i)=><button key={s} className={mode===s?'active':''} aria-pressed={mode===s} onClick={()=>setMode(s)}>{i===0?<ScanLine size={16}/>:i===1?<GitCompareArrows size={16}/>:<Box size={16}/>} {['2D','Ghost','3D'][i]}</button>)}
        </div></div>
        <div className="studio-stage" style={{aspectRatio:dimensions.width+'/'+dimensions.height}}>
          {source!=='demo'&&!replay&&<video key={source+fileName} ref={video} src={source==='file'?objectUrl.current:undefined} muted playsInline autoPlay={source==='camera'} onLoadedMetadata={e=>{
            const v=e.currentTarget
            if(v.videoWidth)setDimensions({width:v.videoWidth,height:v.videoHeight})
            if(Number.isFinite(v.duration))setDuration(v.duration)
          }} onTimeUpdate={e=>{if(!analyzing)setCursor(e.currentTarget.currentTime)}} onError={()=>setStatus('This video is unreadable on this browser. Try MP4 or WebM.')}/>}
          <canvas ref={preview} width={dimensions.width} height={dimensions.height} aria-label="Pose overlay" hidden={mode==='twin'}/>
          {mode==='twin'&&<Suspense fallback={<p>Opening estimated 3D…</p>}><Twin points={current?.world?.length?current.world:current?.points??empty} world={Boolean(current?.world?.length)}/></Suspense>}
          {source==='demo'&&<span className="stage-caption">Illustration · badminton footwork</span>}
        </div>
        <div className="transport">
          <button aria-label={playing?'Pause':'Play'} onClick={()=>{if(video.current){if(video.current.paused){void video.current.play().then(()=>setPlaying(true)).catch(e=>setStatus(String(e)))}else{video.current.pause();setPlaying(false)}}else setPlaying(v=>!v)}}>{playing?<Pause size={17}/>:<Play size={17}/>}</button>
          <input type="range" aria-label="Playback time" min="0" max={maxTime} step=".01" value={Math.min(cursor,maxTime)} disabled={source==='camera'} onChange={e=>{const t=Number(e.target.value);setCursor(t);if(source==='file'&&video.current)video.current.currentTime=t}}/>
          <code>{cursor.toFixed(2)} s</code>
        </div>
        {mode==='ghost'&&<div className="studio-clock">
          <label>Compare <select value={clock} onChange={e=>setClock(e.target.value as 'time'|'phase')}><option value="phase">Match phase</option><option value="time">Elapsed time</option></select></label>
          <span>A <b>{current?.time.toFixed(2)??'–'} s</b> · B <b>{other?.time.toFixed(2)??'–'} s</b></span>
          {clock==='phase'&&!alignment.length&&<small>Comparable visible sequences are required. Showing elapsed frames.</small>}
        </div>}
      </section>
      <aside className="studio-info">
        <h2>Session evidence</h2>
        <p className="studio-notice" role="status">{status}</p>
        <div className="studio-metrics"><div><small>Projected knee angle</small><b>{flex===null?'–':Math.round(flex)+'°'}</b></div><div><small>Frames observed</small><b>{latest.length}</b></div></div>
        {source!=='demo'&&!replay&&<div className="studio-control">
          <label>Pose model <select value={engine} onChange={e=>{setEngine(e.target.value as 'full'|'lite');setLoad('idle');setAnalyzing(false);model.current?.close();model.current=null}} disabled={load==='loading'}><option value="full">Full</option><option value="lite">Lite</option></select></label>
          <button disabled={load==='loading'} onClick={()=>void startPose()}>{analyzing?'Pause pose':'Enable local pose'}</button>
          <small>Squat repetition proposals · {reps}. Use a single-person side view.</small>
          {source==='file'&&<button onClick={()=>void inspectSample()}>Inspect decoded frame</button>}
          {decoded!==null&&<small>Decoded source time {decoded.toFixed(3)} s</small>}
        </div>}
        {mode==='twin'&&<p className="studio-notice">Drag to orbit. Estimated depth is for replay.</p>}
        <div className="studio-control">
          <button onClick={()=>void save()}><Save size={15}/> Save pose track</button>
          {source!=='demo'&&latest.length>2&&<button onClick={()=>{setReference(latest.map(p=>({...p})));setStatus('Current track selected as reference. Open a comparable clip to compare.');setMode('ghost')}}>Use track as reference</button>}
        </div>
        {saved.length>0&&<div className="studio-saved"><h3>Local tracks</h3>{saved.map(entry=><div key={entry.id}><button onClick={()=>openSaved(entry)}>{entry.label} <small>· {entry.samples.length} samples</small></button><button aria-label={'Delete '+entry.label} onClick={()=>void sessions.delete(entry.id).then(refresh)}><X size={15}/></button></div>)}</div>}
      </aside>
    </div>
  </div>
}

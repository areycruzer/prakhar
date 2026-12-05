import { useEffect, useRef, useState, type KeyboardEvent, type MouseEvent } from 'react'
import { measure, type Marks, type Point } from './geometry'
import './calibration.css'

const fixture:Point[]=[{x:115,y:475},{x:685,y:475},{x:530,y:75},{x:270,y:75},{x:400,y:200.301205},{x:377.671115,y:151.10848},{x:428.330501,y:145.68819}]
const labels=['A · Near left','B · Near right','C · Far right','D · Far left','E · Check','L · Left heel','R · Right heel']
const blank=():Marks=>Array(7).fill(null)
const demo={width:'200',length:'300',checkX:'100',checkY:'150',tolerance:'2',tape:'198'}
const inputs:[keyof typeof demo,string][]=[['width','A–B width'],['length','A–D length'],['checkX','E across from A'],['checkY','E from start line'],['tolerance','Check tolerance'],['tape','Witnessed tape']]
const fmt=(n?:number)=>n==null?'—':n.toFixed(1)+' cm'
const polygon=(points:Point[])=>points.map(p=>p.x+','+p.y).join(' ')
const hasFour=(p:Marks)=>p.slice(0,4).every(Boolean)
type Picture={url:string;width:number;height:number}

function ExampleFloor(){
  return <>
    <defs>
      <linearGradient id="pc-floor" x2="0" y2="1"><stop stopColor="#203e37"/><stop offset="1" stopColor="#346357"/></linearGradient>
      <pattern id="pc-grid" width="40" height="40" patternUnits="userSpaceOnUse"><path d="M40 0H0V40" stroke="#fff" strokeOpacity=".09" fill="none"/></pattern>
    </defs>
    <rect width="800" height="550" fill="url(#pc-floor)"/><rect width="800" height="550" fill="url(#pc-grid)"/>
    <polygon points={polygon(fixture.slice(0,4))} fill="#ffffff08" stroke="#abc5ad" strokeWidth="4"/>
    <path d="M115 475H685" stroke="#f0f5db" strokeWidth="8"/>
    <g fill="#cee5d6" fontSize="15" fontWeight="600" letterSpacing="2" textAnchor="middle"><text x="400" y="515">TAKEOFF LINE</text><text x="400" y="41">FAR EDGE</text></g>
    <path d="M384 200.3H416M400 184.3V216.3" stroke="#ffc98e" strokeWidth="4"/>
    {[5,6].map(i=><ellipse key={i} cx={fixture[i].x} cy={fixture[i].y-15} rx="10" ry="16" fill="#d6e6ce" opacity=".75"/>)}
  </>
}
export default function Calibration() {
  const [marks,setMarks]=useState<Marks>(fixture)
  const [values,setValues]=useState(demo)
  const [photo,setPhoto]=useState<Picture>()
  const [active,pick]=useState(4)
  const [warning,warn]=useState('')
  const [checked,confirm]=useState(true)
  const [moved,setMoved]=useState(false)
  const svg=useRef<SVGSVGElement>(null)
  const loadId=useRef(0)
  const w=photo?.width??800,h=photo?.height??550
  const result=measure(marks,+values.width,+values.length,{x:values.checkX===''?NaN:+values.checkX,y:values.checkY===''?NaN:+values.checkY},+values.tolerance)
  const distance=checked?result.distance:undefined
  const tape=+values.tape>0?+values.tape:undefined
  const point=marks[active]
  const radius=Math.max(w,h)*0.017
  useEffect(()=>()=>{if(photo)URL.revokeObjectURL(photo.url)},[photo])
  useEffect(()=>()=>{loadId.current++},[])
  function place(p:Point) {
    if(!Number.isFinite(p.x)||!Number.isFinite(p.y))return
    setMarks(prev=>prev.map((old,i)=>i===active?{x:Math.min(w,Math.max(0,p.x)),y:Math.min(h,Math.max(0,p.y))}:old))
    setMoved(false)
  }
  function click(e:MouseEvent<SVGSVGElement>) {
    const ctm=svg.current?.getScreenCTM()
    if(!ctm)return
    const p=new DOMPoint(e.clientX,e.clientY).matrixTransform(ctm.inverse())
    if(p.x<0||p.x>w||p.y<0||p.y>h)return
    place(p)
    if(!point&&active<6)pick(active+1)
  }
  function nudge(x:number,y:number){place({x:(point?.x??w/2)+x,y:(point?.y??h/2)+y})}
  function key(e:KeyboardEvent<SVGSVGElement>) {
    const d=e.shiftKey?10:1
    const byKey:Record<string,[number,number]>={ArrowUp:[0,-d],ArrowDown:[0,d],ArrowLeft:[-d,0],ArrowRight:[d,0],Enter:[0,0]}
    const offset=byKey[e.key]
    if(offset){e.preventDefault();nudge(...offset)}
  }
  function load(file:File) {
    const id=++loadId.current
    if(!['image/png','image/jpeg','image/webp'].includes(file.type)||file.size>20*1024*1024){warn('Choose a JPEG, PNG or WebP below 20 MB.');return}
    const url=URL.createObjectURL(file)
    const image=new Image()
    image.onload=()=>{
      if(id!==loadId.current){URL.revokeObjectURL(url);return}
      if(!image.naturalWidth||!image.naturalHeight||image.naturalWidth*image.naturalHeight>40000000){
        URL.revokeObjectURL(url);warn('Choose a smaller photo up to 40 megapixels.');return
      }
      setPhoto({url,width:image.naturalWidth,height:image.naturalHeight});setMarks(blank());pick(0);confirm(false);warn('');setMoved(false)
      setValues({width:'',length:'',checkX:'',checkY:'',tolerance:'2',tape:''})
    }
    image.onerror=()=>{URL.revokeObjectURL(url);if(id===loadId.current)warn('This photo could not be opened. The previous view is unchanged.')}
    image.src=url
  }
  function reset(){
    loadId.current++;setPhoto(undefined);setMarks(fixture);setValues(demo);pick(4);confirm(true);warn('');setMoved(false)
  }
  return <div className="pc-page">
    <header><div><small>GATI LAB · FLOOR PLANE</small><h1>Calibrate a landing</h1><p>{photo?'Local photo · stays in this tab':'Worked example · synthetic measurements'}</p></div>
      <div className="pc-tools"><button onClick={reset}>Restore example</button><label className="pc-file">Open local photo<input type="file" accept="image/png,image/jpeg,image/webp" onChange={e=>{const f=e.target.files?.[0];if(f)load(f);e.target.value=''}}/></label></div>
    </header>
    {warning&&<p className="pc-note" role="alert">{warning}</p>}
    <div className="pc-grid">
      <section className="pc-panel">
        <div className="pc-row"><h2>1. Mark the floor</h2><button onClick={()=>{setMarks(blank());pick(0);confirm(false);setMoved(true)}}>Camera moved · clear marks</button></div>
        <p>Choose a marker, then tap its position. Start on the takeoff line and follow the perimeter A → B → C → D. Place E on a separate measured mark inside the rectangle.</p>
        <div className="pc-tools">{labels.map((name,i)=><button key={name} aria-pressed={i===active} onClick={()=>pick(i)}>{name}{!marks[i]?' +':''}</button>)}</div>
        <svg ref={svg} viewBox={'0 0 '+w+' '+h} style={{aspectRatio:w+'/'+h}} role="group" aria-label={'Position '+labels[active]+'. Arrow keys move one pixel. Shift moves ten. Enter places at centre.'} className="pc-board" tabIndex={0} onClick={click} onKeyDown={key}>
          {photo?<image href={photo.url} width={w} height={h}/>:<ExampleFloor/>}
          {hasFour(marks)&&<polygon points={polygon(marks.slice(0,4) as Point[])} stroke="#d1ff91" strokeWidth={radius*.18} strokeDasharray={radius*.6+' '+radius*.4} fill="#c5ff7109"/>}
          {marks.map((p,i)=>p&&<g key={i} transform={'translate('+p.x+','+p.y+')'} pointerEvents="none">
            {active===i&&<circle r={radius*1.45} fill="none" stroke="#fff" strokeWidth={radius*.16}/>}
            <circle r={radius} stroke="#10251f" strokeWidth={radius*.11} fill={i===4?'#ffcb78':i>4?'#9cddff':'#c8fa86'}/>
            <text textAnchor="middle" dominantBaseline="central" fontSize={radius*1.23} fontWeight="800" fill="#17291f">{labels[i][0]}</text>
          </g>)}
        </svg>
        <div className="pc-row"><b>{labels[active]}</b><span>{point?point.x.toFixed(1)+', '+point.y.toFixed(1)+' px':'Unplaced'}</span></div>
        <div className="pc-tools">{([[ -1,0,'Left'],[0,-1,'Up'],[0,1,'Down'],[1,0,'Right']] as const).map(([dx,dy,label])=><button key={label} onClick={()=>nudge(dx,dy)}>{label}</button>)}<button onClick={()=>{setMarks(marks.map((p,i)=>i===active?null:p))}}>Clear selected</button></div>
        <p>Focus the image and use arrow keys to move one pixel. Hold Shift for ten pixels. Enter places a missing marker at the centre.</p>
      </section>
      <section className="pc-panel">
        <h2>2. Check the scale</h2>
        <p>Use centimetres. Measure E independently across the line from A and perpendicular to the line. E is excluded from the four-point fit.</p>
        <div className="pc-fields">{inputs.map(([key,name])=><label key={key}>{name}<input type="number" min="0" max={key==='tolerance'?10:undefined} step="any" value={values[key]} onChange={e=>setValues({...values,[key]:e.target.value})}/></label>)}</div>
        <div aria-live="polite" className={'pc-check '+(result.passed?'pc-good':'')}><b>{result.passed?'Independent check passed':'Distance withheld'}</b>
          <p>Check error · {fmt(result.checkError)}</p>
          {result.checkLocation&&<p>Mapped E · {fmt(result.checkLocation.x)} across, {fmt(result.checkLocation.y)} from line</p>}
          {moved&&<p>Calibration cleared. Use an image from the current camera position.</p>}
          {result.reason&&<p>{result.reason}</p>}
        </div>
        <h2>3. Compare heel marks</h2>
        <label className="pc-confirm"><input type="checkbox" checked={checked} onChange={e=>confirm(e.target.checked)}/>I can verify both grounded heel contacts and the original camera position.</label>
        <div className="pc-reading" aria-live="polite">
          <span>Nearer heel · perpendicular to A–B</span>
          <strong>{fmt(distance)}</strong>
          {checked&&result.heels&&<p>Left {fmt(result.heels[0].y)} · Right {fmt(result.heels[1].y)}</p>}
          {distance!=null&&tape!=null?<p>Tape {fmt(tape)} · absolute difference {fmt(Math.abs(distance-tape))}</p>:<p>Keep the witnessed reading independently.</p>}
        </div>
        <p>One check is a local scale test. This tool assumes a flat floor and a fixed view. Lens distortion, hidden contacts and a moved camera can invalidate the estimate. A coach decides whether to accept the attempt.</p>
      </section>
    </div>
  </div>
}

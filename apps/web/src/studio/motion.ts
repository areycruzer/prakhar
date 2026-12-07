export type Point = {x:number; y:number; z:number; visibility?:number}
export type Sample = {time:number; points:Point[]; world?:Point[]}
export const connections = [[11,12],[11,13],[13,15],[12,14],[14,16],[11,23],[12,24],[23,24],[23,25],[25,27],[24,26],[26,28],[27,29],[29,31],[28,30],[30,32],[0,11],[0,12]]

export function kneeAngle(points: Point[], width=1,height=1): number | null {
  const left = [23,25,27], right = [24,26,28]
  const weakest = (ids:number[])=> Math.min(...ids.map(i=>points[i]?.visibility ?? (points[i]?1:0)))
  const ids=weakest(left)>=weakest(right)?left:right
  if (weakest(ids)<0.6) return null
  const [hip,knee,ankle]=ids.map(i=>points[i])
  const ax=(hip.x-knee.x)*width, ay=(hip.y-knee.y)*height
  const bx=(ankle.x-knee.x)*width, by=(ankle.y-knee.y)*height
  const length=Math.hypot(ax,ay)*Math.hypot(bx,by)
  return length>0 ? Math.acos(Math.min(1,Math.max(-1,(ax*bx+ay*by)/length)))*180/Math.PI : null
}

export function countReps(angles: (number|null)[]) {
  let ready=false, lowered=false, count=0
  for(const angle of angles){
    if(angle===null){ready=false;lowered=false}
    else if(angle>=155){
      if(ready&&lowered)count+=1
      ready=true
      lowered=false
    }else if(ready&&angle<=105){lowered=true}
  }
  return count
}

export function phaseAlignment(a: number[], b:number[]): [number,number][] {
  if(!a.length || !b.length || a.some(x=>!Number.isFinite(x)) || b.some(x=>!Number.isFinite(x))) return []
  const cost=Array.from({length:a.length+1},()=>new Float64Array(b.length+1).fill(Infinity))
  cost[0][0]=0
  for(let i=1;i<=a.length;i++)for(let j=1;j<=b.length;j++){
    if(Math.abs(i/a.length-j/b.length)>Math.max(.24,1/a.length,1/b.length)) continue
    cost[i][j]=Math.abs(a[i-1]-b[j-1])+Math.min(cost[i-1][j],cost[i][j-1],cost[i-1][j-1])
  }
  const path:[number,number][]=[]
  let i=a.length,j=b.length
  if(!Number.isFinite(cost[i][j])) return []
  while(i>0&&j>0){
    path.push([i-1,j-1])
    const d=cost[i-1][j-1],u=cost[i-1][j],l=cost[i][j-1]
    if(d<=u&&d<=l){i--;j--}
    else if(u<=l)i--
    else j--
  }
  return path.reverse()
}

export function demoPose(progress:number, reference=false): Point[] {
  const lean=Math.sin(progress*Math.PI), spread=Math.sin(progress*Math.PI*2)
  const bodyX=.47+.13*lean+(reference?.025:0)
  const pts: Point[]=Array.from({length:33},()=>({x:bodyX,y:.48,z:0,visibility:0}))
  const values: Record<number,[number,number,number]> = {
    0:[.02,.21,-.05], 11:[-.08,.31,.035],12:[.09,.31,-.04],
    13:[-.12-.07*lean,.42,.06],14:[.14+.05*spread,.42,-.12],
    15:[-.18-.11*lean,.43,.09],16:[.17+.21*spread,.46,-.19],
    23:[-.048,.54-.035*lean,.05],24:[.048,.54-.035*lean,-.025],
    25:[-.12-.08*lean,.69,.09],26:[.09+.09*lean,.67,-.085],
    27:[-.14-.17*lean,.83,.13],28:[.13+.07*lean,.81,-.11],
    29:[-.17-.17*lean,.845,.14],30:[.10+.07*lean,.83,-.13],
    31:[-.12-.17*lean,.85,.16],32:[.17+.075*lean,.825,-.17],
  }
  Object.entries(values).forEach(([index,[x,y,z]])=>{pts[Number(index)]={x:bodyX+x,y,z,visibility:1}})
  return pts
}

// A visible connected segment also works for upper-body and seated observations.
export function hasPose({points}: Sample): boolean {
  const visible=(p:Point|undefined)=>p && Number.isFinite(p.x) && Number.isFinite(p.y) && (p.visibility??1)>=.55
  return connections.some(([a,b])=>visible(points[a])&&visible(points[b]))
}

export function insertSample(track:Sample[], sample:Sample):Sample[]{
  const last=track.at(-1)
  if(!last||sample.time>last.time+.00001) return [...track.slice(-3599),sample]
  return [...track.filter(s=>Math.abs(s.time-sample.time)>.00001),sample].sort((a,b)=>a.time-b.time).slice(-3600)
}

// Camera observations use the preview clock. A recording starts a new local timeline.
export function recordingSlice(track:Sample[], start:number, end:number):Sample[]{
  return track.filter(s=>s.time>=start&&s.time<=end).map(s=>({...s,time:s.time-start}))
}

// A paused or scrubbed video must never draw a pose from a later source frame.
export function atTime(track:Sample[], time:number):Sample|undefined {
  const observed=track.findLast(s=>s.time<=time+.00001)
  return observed&&time-observed.time<=.35?observed:undefined
}

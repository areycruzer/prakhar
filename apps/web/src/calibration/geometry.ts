export type Point = { x:number; y:number }
export type Marks = (Point|null)[]
export type CalibrationResult = {
  reason?:string
  checkError?:number
  checkLocation?:Point
  passed:boolean
  heels?:[Point,Point]
  distance?:number
}
const cross=(p:Point,q:Point,r:Point)=>(q.x-p.x)*(r.y-p.y)-(q.y-p.y)*(r.x-p.x)
const distance=(p:Point,q:Point)=>Math.hypot(p.x-q.x,p.y-q.y)
const finite=(p:Point)=>Number.isFinite(p.x)&&Number.isFinite(p.y)
const inside=(p:Point,w:number,h:number)=>finite(p)&&p.x>=-1e-6&&p.y>=-1e-6&&p.x<=w+1e-6&&p.y<=h+1e-6

// Solve an 8-parameter projective mapping after centering and scaling the image.
// The local origin is inside the quad, so the normalized denominator can be set to 1 there.
export function projectiveMap(corners:Point[],width:number,length:number) {
  if(corners.length!==4||!corners.every(finite)||![width,length].every(n=>Number.isFinite(n)&&n>0))return null
  const cx=corners.reduce((n,p)=>n+p.x/4,0),cy=corners.reduce((n,p)=>n+p.y/4,0)
  const scale=Math.max(...corners.map(p=>distance(p,{x:cx,y:cy})))
  if(scale<5)return null
  const normalize=(p:Point)=>({x:(p.x-cx)/scale,y:(p.y-cy)/scale})
  const points=corners.map(normalize)
  const turns=points.map((p,i)=>cross(p,points[(i+1)%4],points[(i+2)%4]))
  if(!turns.every(x=>x>0.025)&&!turns.every(x=>x< -0.025))return null
  const rows:number[][]=[]
  points.forEach(({x,y},i)=>{
    const u=i===1||i===2?1:0,v=i>=2?1:0
    rows.push([x,y,1,0,0,0,-x*u,-y*u,u],[0,0,0,x,y,1,-x*v,-y*v,v])
  })
  for(let col=0;col<8;col++){
    let pivot=col
    for(let row=col+1;row<8;row++)if(Math.abs(rows[row][col])>Math.abs(rows[pivot][col]))pivot=row
    if(Math.abs(rows[pivot][col])<1e-9)return null
    ;[rows[col],rows[pivot]]=[rows[pivot],rows[col]]
    const k=rows[col][col]
    for(let j=col;j<9;j++)rows[col][j]/=k
    for(let i=0;i<8;i++)if(i!==col){
      const q=rows[i][col]
      for(let j=col;j<9;j++)rows[i][j]-=q*rows[col][j]
    }
  }
  const [a,b,c,d,e,f,g,h]=rows.map(r=>r[8])
  if(points.some(p=>g*p.x+h*p.y+1<0.025))return null
  return (p:Point):Point=>{
    const {x,y}=normalize(p)
    const denominator=g*x+h*y+1
    return {x:width*(a*x+b*y+c)/denominator,y:length*(d*x+e*y+f)/denominator}
  }
}

export function measure(marks:Marks,width:number,length:number,control:Point,tolerance:number):CalibrationResult {
  const fail=(reason:string):CalibrationResult=>({passed:false,reason})
  if(![width,length,tolerance].every(n=>Number.isFinite(n)&&n>0))return fail('Enter positive dimensions and a check tolerance.')
  if(tolerance>10)return fail('Choose a check tolerance of 10 cm or less for this demo.')
  if(marks.length<4||marks.slice(0,4).some(p=>!p))return fail('Place A, B, C and D around the measured rectangle.')
  const corners=marks.slice(0,4) as Point[]
  const transform=projectiveMap(corners,width,length)
  if(!transform)return fail('The corners cross, overlap or are too compressed. Mark the perimeter in order.')
  if(!marks[4])return fail('Mark the independent check point E before measuring.')
  if(!inside(control,width,length)||Math.min(control.x,control.y,width-control.x,length-control.y)<1e-6)return fail('E must be a separately measured point inside the rectangle.')
  if(corners.some(p=>distance(p,marks[4]!)<3))return fail('Choose a check point distinct from the four fitted corners.')
  const checkLocation=transform(marks[4])
  if(!inside(checkLocation,width,length))return fail('Check point E is outside the measured area.')
  const checkError=distance(control,checkLocation)
  if(checkError>tolerance+1e-7)return {passed:false,reason:'Check failed. Verify dimensions and marker locations before measuring.',checkError,checkLocation}
  const valid={passed:true,checkError,checkLocation}
  if(!marks[5]||!marks[6])return {...valid,reason:'Mark both grounded heels to compare against the tape.'}
  const heels:[Point,Point]=[transform(marks[5]),transform(marks[6])]
  if(heels.some(p=>!inside(p,width,length)))return {...valid,reason:'Both heels must lie within the measured floor area.'}
  if(distance(marks[5],marks[6])<1)return {...valid,reason:'Mark the two heel contacts separately.'}
  return {...valid,heels,distance:Math.max(0,Math.min(heels[0].y,heels[1].y))}
}

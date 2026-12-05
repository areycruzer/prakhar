export type Observation = { track_id:number; label:'person'|'sports ball'; bbox_xyxy_px:[number,number,number,number]; confidence:number }
export type Frame = { frame:number; timestamp_ms:number; observations:Observation[] }
export type Evidence = { schema:'prakhar.geometry.v1'; benchmark:'unverified'; review_required:true; checkpoint_revision:string; width_px:number; height_px:number; frames:Frame[] }

function finite(value:unknown):value is number {
  return typeof value==='number'&&Number.isFinite(value)
}
function object(value:unknown):value is Record<string,unknown>{
  return !!value&&typeof value==='object'&&!Array.isArray(value)
}

export function readEvidence(text:string):Evidence{
  if(text.length>4_000_000)throw Error('The geometry file exceeds 4 MB.')
  const root:unknown=JSON.parse(text)
  if(!object(root)||root.schema!=='prakhar.geometry.v1'||root.benchmark!=='unverified'||root.review_required!==true||typeof root.checkpoint_revision!=='string'||!/^[a-f0-9]{40}$/.test(root.checkpoint_revision))throw Error('Unknown geometry evidence version.')
  const width=root.width_px,height=root.height_px
  if(!finite(width)||!finite(height)||width<=0||height<=0||width>16384||height>16384||!Array.isArray(root.frames)||root.frames.length>2000||!root.frames.length)throw Error('Invalid source size or frame count.')
  let previousTime=-1,previousFrame=-1
  const frames=root.frames.map((frame:unknown):Frame=>{
    if(!object(frame)||!finite(frame.frame)||!Number.isInteger(frame.frame)||frame.frame<=previousFrame||!finite(frame.timestamp_ms)||frame.timestamp_ms<0||frame.timestamp_ms<=previousTime||!Array.isArray(frame.observations)||frame.observations.length>200)throw Error('Frames must use ordered source timestamps.')
    previousTime=frame.timestamp_ms;previousFrame=frame.frame
    const observations=frame.observations.map((observation:unknown):Observation=>{
      if(!object(observation)||!finite(observation.track_id)||!Number.isInteger(observation.track_id)||observation.track_id<0||(observation.label!=='person'&&observation.label!=='sports ball')||!finite(observation.confidence)||observation.confidence<0||observation.confidence>1)throw Error('Invalid track observation.')
      const b=observation.bbox_xyxy_px
      if(!Array.isArray(b)||b.length!==4||!b.every(finite)||b[0]<0||b[1]<0||b[2]>width||b[3]>height||b[2]<=b[0]||b[3]<=b[1])throw Error('Invalid source-pixel box.')
      return { track_id:observation.track_id,label:observation.label,confidence:observation.confidence,bbox_xyxy_px:[b[0],b[1],b[2],b[3]] }
    })
    return {frame:frame.frame,timestamp_ms:frame.timestamp_ms,observations}
  })
  return {schema:'prakhar.geometry.v1',benchmark:'unverified',review_required:true,checkpoint_revision:root.checkpoint_revision,width_px:width,height_px:height,frames}
}

import { expect,test } from 'vitest'
import { readEvidence } from './evidence'
const file={schema:'prakhar.geometry.v1',benchmark:'unverified',review_required:true,checkpoint_revision:'0'.repeat(40),width_px:640,height_px:480,frames:[{frame:0,timestamp_ms:0,observations:[{track_id:1,label:'person',bbox_xyxy_px:[1,2,49,90],confidence:.8}]}]}
test('accepts bounded model geometry',()=>expect(readEvidence(JSON.stringify(file)).frames[0].observations[0].track_id).toBe(1))
test('rejects malformed box bounds and unordered time',()=>{
 expect(()=>readEvidence(JSON.stringify({...file,width_px:20}))).toThrow('pixel box')
 expect(()=>readEvidence(JSON.stringify({...file,frames:[...file.frames,{...file.frames[0],frame:2}]}))).toThrow('timestamps')
})

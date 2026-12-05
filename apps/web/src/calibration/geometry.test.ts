import {describe,expect,it} from 'vitest'
import {measure,projectiveMap,type Point} from './geometry'

const rect=[{x:115,y:475},{x:685,y:475},{x:530,y:75},{x:270,y:75}]
const e={x:400,y:200.301205}
const marks=[...rect,e,{x:377.671115,y:151.10848},{x:428.330501,y:145.68819}]
const check={x:100,y:150}
const read=(p:Point[])=>measure(p,200,300,check,2)
describe('Measured floor',()=>{
  it('fits a perspective rectangle and tests an unused interior control',()=>{
    const result=read(marks)
    expect(result.checkError).toBeLessThan(.001)
    expect(result.distance).toBeCloseTo(198,4)
    expect(result.heels?.[1].y).toBeCloseTo(204,4)
  })
  it('rejects crossed, collapsed, nearly linear and repeated corners',()=>{
    expect(projectiveMap([rect[0],rect[2],rect[1],rect[3]],200,300)).toBeNull()
    expect(projectiveMap(rect.map(p=>({...p,y:40})),200,300)).toBeNull()
    expect(projectiveMap(rect.map(p=>({...p,y:p.y/5000})),200,300)).toBeNull()
    expect(projectiveMap([rect[1],...rect.slice(1)],200,300)).toBeNull()
  })
  it('withholds the distance for a wrong scale and check placed on a corner',()=>{
    expect(measure(marks,200,380,check,2).distance).toBeUndefined()
    expect(read([...rect,rect[1],...marks.slice(5)]).passed).toBe(false)
    expect(measure(marks,200,300,check,0).passed).toBe(false)
  })
  it('withholds the distance for missing, duplicated or out-of-plane contacts',()=>{
    expect(read(marks.slice(0,6)).distance).toBeUndefined()
    expect(read([...marks.slice(0,6),marks[5]]).distance).toBeUndefined()
    expect(read([...marks.slice(0,6),{x:798,y:15}]).distance).toBeUndefined()
    expect(measure([null,...marks.slice(1)],200,300,check,2).distance).toBeUndefined()
  })
  it('is invariant to image offset, scale and rotation',()=>{
    const changed=marks.map(p=>({x:2000-3*p.y,y:3*p.x+400}))
    expect(read(changed).distance).toBeCloseTo(198,4)
  })
})

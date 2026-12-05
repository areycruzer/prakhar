import {describe,expect,it} from 'vitest'
import {report,seed} from './model'
import {getStationProgress,latestAttempts,stations,validateAttempt} from './Fitness'
import {recommendation} from './Officials'

const t=(en:string)=>en
describe('Local registers',()=>{
  it('keeps equal finish times separate from pace changes',()=>{
    const db=seed(),r=report(db,db.people[2])
    expect(r.series.map(s=>s.splits!.reduce((a,b)=>a+b))).toEqual([160,160])
    expect(r.series.map(s=>s.value)).toEqual([12,4])
    expect(r.met).toBe(true)
  })
  it('reopens the exact setup goal when the leading attempt is invalidated',()=>{
    const db=seed(), station=stations(t)[0]
    const best=()=>getStationProgress(db,db.attempts.at(-1)!,station)
    expect(best()).toMatchObject({best:200,met:true})
    db.attempts.push({...db.attempts[1],status:'invalid',revision:2})
    expect(latestAttempts(db.attempts)).toHaveLength(3)
    expect(best()).toMatchObject({best:198,met:false})
    db.attempts.unshift({...db.attempts[1],id:'other',value:220,sport:'Cricket'})
    expect(best().best).toBe(198)
  })
  it('excludes a mismatched retest and prevents referrals from one observation',()=>{
    const db=seed(),person=db.people[0]
    db.sessions.find(s=>s.id===db.goals[0].retest)!.protocol='Random feeds'
    expect(report(db,person).met).toBeUndefined()
    expect(recommendation(db,db.people[3],t)).toMatch(/second/)
  })
  it('allows an independent 800 m total while challenging inconsistent partial evidence',()=>{
    const station=stations(t)[4]
    const v={status:'confirm',value:'160',lap1:'',lap2:''}
    expect(validateAttempt(station,v,t)).toBeUndefined()
    expect(validateAttempt(station,{...v,lap1:'78'},t)).toBeTruthy()
    expect(validateAttempt(station,{...v,lap1:'78',lap2:'83'},t)).toBeTruthy()
    expect(validateAttempt(station,{...v,lap1:'78',lap2:'82'},t)).toBeUndefined()
  })
})

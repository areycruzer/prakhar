import { describe, expect, it } from 'vitest'
import { gap } from './Athletics'
import { returns } from './Badminton'
import { inside, targetScore } from './Cricket'
import type { Ball } from './Cricket'
import { escaped } from './Football'
import type { Play } from './Football'
import { catalog } from './catalog'
import { errors, exampleRows, ledgers } from './ledgers'

describe('Sport-specific decision rules', () => {
  it('keeps the same 800 m finish while changing the pacing decision', () => {
    const run = {first:74,finish:160,source:'Stopwatch'}
    expect(gap(run)).toBe(12)
    expect(gap({...run,first:78})).toBe(4)
    expect(gap({...run,first:null})).toBeNull()
  })
  it('counts exactly one second and holds a goal until all feeds are resolved', () => {
    expect(returns([1,1,1,1,1,1,1,.95,1.2,1.01])).toMatchObject({value:'8/10',achieved:true})
    expect(returns([1,1,1,1,1,1,1,.95,1.2,null])).toMatchObject({value:'8/9',achieved:null,pending:1})
  })
  it('preserves the denominator when a reviewer reverses a boundary call', () => {
    const balls: Ball[] = Array.from({length:12},(_,i) => ({call:i<8?'Inside':'Outside',flagged:false,point:null}))
    expect(inside([65,51])).toBe(true)
    expect(inside([66,51])).toBe(false)
    balls[7].flagged=true
    expect(targetScore(balls)).toMatchObject({value:'8/12',achieved:true})
    balls[7].call='Outside'
    expect(targetScore(balls)).toMatchObject({value:'7/12',achieved:false})
    balls[7].call='Unresolved'
    expect(targetScore(balls)).toMatchObject({value:'7/11',pending:1,achieved:null})
  })
  it('requires a controlled reception across the line in the original possession', () => {
    const p: Play = {passer:'One',receiver:'Two',start:24,end:73,lane:50,same:true,outcome:'Controlled'}
    expect(escaped(p)).toBe(true)
    expect(escaped({...p,end:55})).toBe(false)
    expect(escaped({...p,outcome:'Incomplete pass'})).toBe(false)
    expect(escaped({...p,same:false})).toBe(false)
    expect(escaped({...p,receiver:''})).toBeNull()
  })
})

describe('Session ledgers', () => {
  it('covers every catalog entry exactly once and validates sample rows', () => {
    const keys = [...Object.keys(ledgers),'athletics','badminton','cricket','football']
    expect(keys).toHaveLength(16)
    expect(catalog.map(s=>s.id).sort()).toEqual(keys.sort())
    for (const config of Object.values(ledgers)) {
      const rows = exampleRows(config)
      rows.forEach((r,i) => expect(errors(config,r,rows.filter((_,j) => j!==i))).toBe(''))
      expect(config.metric([]).value).not.toContain('NaN')
    }
  })
  it('keeps dead balls, unresolved serves and turnovers distinct', () => {
    const metric = (s: string) => ledgers[s].metric(exampleRows(ledgers[s]))
    expect(metric('basketball').value).toBe('2/4')
    expect(metric('volleyball')).toMatchObject({value:'2/4',pending:1})
    expect(metric('table-tennis')).toMatchObject({value:'2/4',pending:1})
    expect(metric('handball').value).toBe('2/4')
  })
  it('rejects duplicate circle entries and unknown controlled receptions', () => {
    const c=ledgers.hockey
    const [row]=exampleRows(c)
    expect(errors(c,row,[row])).toMatch(/already/)
    expect(errors(c,{...row,receiver:''},[])).toMatch(/Identify/)
  })
  it('keeps mixed pool lengths and overlapping transitions apart', () => {
    const pool=ledgers.swimming
    const rows=exampleRows(pool)
    rows[0].pool='50 m'
    expect(pool.metric(rows).value).toBe('Mixed')
    const gym=ledgers.gymnastics
    const [first,second]=exampleRows(gym)
    expect(errors(gym,{...second,start:'2.9'},[first])).toMatch(/overlap/)
    expect(gym.metric(exampleRows(gym)).value).toBe('3/4')
  })
  it('flags broken raid continuity and bout totals', () => {
    const k=ledgers.kabaddi
    const raids=exampleRows(k)
    raids[1].beforeUs='4'
    expect(k.metric(raids).pending).toBe(1)
    const w=ledgers.wrestling
    const bouts=exampleRows(w)
    expect(w.metric(bouts).pending).toBe(1)
    bouts[1].otherTotal='4'
    expect(w.metric(bouts).pending).toBe(0)
  })
  it('separates rest and supervision, detects duplicate bouts, and preserves a published zero', () => {
    const b=ledgers.boxing
    expect(b.metric(exampleRows(b)).value).toBe('2/3')
    expect(b.extra?.(exampleRows(b))[1]).toBe('330 s')
    const j=ledgers.judo
    const [bout]=exampleRows(j)
    expect(errors(j,bout,[bout])).toMatch(/already/)
    const a=ledgers.archery
    const rows=exampleRows(a)
    expect(a.metric(rows)).toMatchObject({value:'2/3',pending:1})
    rows[2]={...rows[2],score:'0',source:'Sheet 3'}
    expect(a.metric(rows)).toMatchObject({value:'3/3',pending:0})
  })
})

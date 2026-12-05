import { expect, test } from 'vitest'
import { atTime, countReps, demoPose, hasPose, insertSample, kneeAngle, phaseAlignment, recordingSlice } from './motion'
test('drops missing observations and completes only fully visible repetitions', () => {
  expect(countReps([160,100,160,100,null,160,100,130,160])).toBe(2)
  expect(kneeAngle([])).toBeNull()
})
test('phase paths span samples and reject missing angles', () => {
  const path=phaseAlignment([12,30,12],[12,30,30,12])
  expect(path[0]).toEqual([0,0])
  expect(path.at(-1)).toEqual([2,3])
  expect(phaseAlignment([12,Number.NaN],[12])).toEqual([])
})
test('the disclosed illustration has visible body segments', () => {
  expect(demoPose(.5).length).toBe(33)
  expect(kneeAngle(demoPose(.5))).not.toBeNull()
})

test('a connected visible segment is accepted even if legs are hidden',()=>{
  const sample={time:0,points:demoPose(0)}
  expect(hasPose({time:0,points:[]})).toBe(false)
  sample.points.forEach(p=>p.visibility=0)
  expect(hasPose(sample)).toBe(false)
  sample.points[11].visibility=1
  sample.points[13].visibility=1
  expect(hasPose(sample)).toBe(true)
  expect(kneeAngle(sample.points)).toBeNull()
})
test('seeks replace a decoded timestamp and keep nearby distinct frames sorted',()=>{
  const sample=(time:number)=>({time,points:[]})
  const samples=[sample(0),sample(.2),sample(.4)]
  const replaced=insertSample(samples,{time:.2,points:demoPose(0)})
  expect(replaced).toHaveLength(3)
  expect(hasPose(replaced[1])).toBe(true)
  expect(insertSample(replaced,sample(.215)).map(s=>s.time)).toEqual([0,.2,.215,.4])
})
test('recorded pose observations exclude pre-roll and rebase without mutating camera history',()=>{
  const samples=[.1,1,1.25,1.5,2].map(time=>({time,points:[]}))
  expect(recordingSlice(samples,1,1.5).map(s=>s.time)).toEqual([0,.25,.5])
  expect(samples[1].time).toBe(1)
})

test('scrubbing never borrows a future pose or bridges an unobserved gap',()=>{
  const samples=[1.2,1.4].map(time=>({time,points:[]}))
  expect(atTime(samples,1.37)?.time).toBe(1.2)
  expect(atTime(samples,1.1)).toBeUndefined()
  expect(atTime(samples,2)).toBeUndefined()
})

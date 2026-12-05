import { expect, test } from 'vitest'
import { countReps, demoPose, kneeAngle, phaseAlignment } from './motion'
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

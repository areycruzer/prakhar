import { expect, it } from 'vitest'
import { readTcx, TCX_LIMIT, timingFromLaps } from './tcx'

const first = { seconds: '78.34', metres: '400.2' }
const second = { seconds: '82.01', metres: '399.8' }

it('converts two TCX lap durations into a cumulative finish in hundredths', () => {
  expect(timingFromLaps([first,second])).toEqual({ first:78.34, second:82.01, finish:160.35, distances:[400.2,399.8] })
})
it('requires two individual lap distances and times', () => {
  expect(() => timingFromLaps([first])).toThrow(/two/)
  expect(() => timingFromLaps([first,second,second])).toThrow(/two/)
  expect(() => timingFromLaps([first,{...second,seconds:null}])).toThrow(/TotalTimeSeconds/)
  expect(() => timingFromLaps([first,{...second,metres:''}])).toThrow(/DistanceMeters/)
  expect(() => timingFromLaps([first,{...second,metres:'500'}])).toThrow(/395/)
  expect(() => timingFromLaps([first,{...second,seconds:'0'}])).toThrow(/positive/)
})
it('rejects oversized input and XML document types before parsing', async () => {
  await expect(readTcx(new File(['a'.repeat(TCX_LIMIT+1)],'large.tcx'))).rejects.toThrow(/2 MiB/)
  await expect(readTcx(new File(['<!DOCTYPE test>'],'unsafe.tcx'))).rejects.toThrow(/entity/)
})

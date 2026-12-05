// Original browser reader. Lap field names follow the TCX schema documented in
// https://github.com/philhofer/tcx/blob/84b8274e31dcd8a88b2c08826354f547034c5899/tcxschema.go#L21-L41
export const TCX_LIMIT = 2 * 1024 * 1024
type LapFields = { seconds: string | null; metres: string | null }
function decimal(value: string | null, field: string) {
  if (!value || !/^\d+(?:\.\d+)?$/.test(value.trim()) || !Number.isFinite(Number(value))) {
    throw new Error('Each lap needs a valid ' + field + ' value.')
  }
  return Number(value)
}
export function timingFromLaps(laps: LapFields[]) {
  if (laps.length !== 2) throw new Error('Select a TCX activity with exactly two recorded laps.')
  const split = laps.map(lap => {
    const metres = decimal(lap.metres, 'DistanceMeters')
    if (Math.abs(metres - 400) > 5) throw new Error('Each lap must cover 395–405 m.')
    const seconds = decimal(lap.seconds, 'TotalTimeSeconds')
    if (seconds < .01 || seconds > 3600) throw new Error('Each lap must have a positive time of at least 0.01 s.')
    return { metres, ticks: Math.round(seconds * 100) }
  })
  const finish = (split[0].ticks + split[1].ticks) / 100
  if (finish > 3600) throw new Error('Combined lap time exceeds the 60-minute timing limit.')
  return { first: split[0].ticks/100, second: split[1].ticks/100, finish, distances: split.map(s => s.metres) }
}

export async function readTcx(file: File) {
  if (!/\.tcx$/i.test(file.name) || !file.size || file.size > TCX_LIMIT) throw new Error('Choose a non-empty .tcx file up to 2 MiB.')
  const xml = await file.text()
  if (/<!\s*(?:DOCTYPE|ENTITY)/i.test(xml)) throw new Error('TCX files with document type or entity declarations are unsupported.')
  const doc = new DOMParser().parseFromString(xml, 'application/xml')
  const root = doc.documentElement
  if (root.localName !== 'TrainingCenterDatabase' || doc.getElementsByTagNameNS('*','parsererror').length) throw new Error('Could not read this TCX document.')
  const children = (el: Element, name: string) => Array.from(el.children).filter(n => n.localName === name && n.namespaceURI === root.namespaceURI)
  const activities = children(root, 'Activities').flatMap(el => children(el, 'Activity'))
  if (activities.length !== 1) throw new Error('Select a file with one running activity.')
  const sport = activities[0].getAttribute('Sport')
  if (sport && sport.toLowerCase() !== 'running') throw new Error('Choose a running activity.')
  const laps = children(activities[0], 'Lap')
  const field = (lap: Element, name: string) => {
    const matches = children(lap, name)
    return matches.length === 1 && matches[0].childElementCount === 0 ? matches[0].textContent : null
  }
  return timingFromLaps(laps.map(lap => ({ metres: field(lap,'DistanceMeters'), seconds: field(lap,'TotalTimeSeconds') })))
}

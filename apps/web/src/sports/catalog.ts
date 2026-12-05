export type Sport = {
  id: string
  name: string
  facility: string
  category: string
  description: string
}

export const catalog: Sport[] = [
  { id: 'athletics', name: 'Athletics', facility: '400 m track', category: 'Track & pool', description: 'Compare lap splits and pacing across two 800 m runs.' },
  { id: 'badminton', name: 'Badminton', facility: 'Badminton court', category: 'Court', description: 'Time returns to base across a six-corner drill.' },
  { id: 'cricket', name: 'Cricket', facility: 'Practice pitch', category: 'Field', description: 'Review first bounces against a fixed target zone.' },
  { id: 'football', name: 'Football', facility: 'Football pitch', category: 'Field', description: 'Follow a team through pressure, pass and reception.' },
  { id: 'basketball', name: 'Basketball', facility: 'Basketball court', category: 'Court', description: 'Track which lineup secures the rebound after a miss.' },
  { id: 'hockey', name: 'Hockey', facility: 'Hockey turf', category: 'Field', description: 'Compare controlled circle entries by side.' },
  { id: 'swimming', name: 'Swimming', facility: 'Swimming pool', category: 'Track & pool', description: 'Review wall touches and pace for matched lengths.' },
  { id: 'volleyball', name: 'Volleyball', facility: 'Volleyball court', category: 'Court', description: 'Check serve reception quality by rotation.' },
  { id: 'gymnastics', name: 'Gymnastics', facility: 'Gymnastics hall', category: 'Scoring', description: 'Separate planned holds from pauses in a routine.' },
  { id: 'table-tennis', name: 'Table tennis', facility: 'Table tennis hall', category: 'Court', description: 'Log return placement for each serve pattern.' },
  { id: 'kabaddi', name: 'Kabaddi', facility: 'Kabaddi mat', category: 'Court', description: 'Reconcile each raid with the score by half.' },
  { id: 'handball', name: 'Handball', facility: 'Handball court', category: 'Court', description: 'Measure time to shot and count lost transitions.' },
  { id: 'wrestling', name: 'Wrestling', facility: 'Wrestling mat', category: 'Scoring', description: 'Check period points against the official bout result.' },
  { id: 'boxing', name: 'Boxing', facility: 'Training hall', category: 'Scoring', description: 'Compare planned rounds, supervised time and rest.' },
  { id: 'judo', name: 'Judo', facility: 'Judo hall', category: 'Scoring', description: 'Review official bout scores and penalty records.' },
  { id: 'archery', name: 'Archery', facility: 'Records desk', category: 'Scoring', description: 'Reconcile published scores and attendance by meet.' },
]

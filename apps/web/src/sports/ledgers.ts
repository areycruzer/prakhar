import { fraction } from './records'
import type { Metric } from './records'

export type Row = Record<string, string>
export type Field = { key: string; label: string; options?: string[]; min?: number; max?: number; step?: number; optional?: boolean; when?: (r: Row) => boolean }
export type Ledger = {
  title: string; noun: string; rule: string; fields: Field[]; sample: string[][]
  metric: (rows: Row[]) => Metric; group: string; chart: string
  check?: (r: Row, others: Row[]) => string
  flag?: (r: Row, rows: Row[]) => string
  visual?: { key: string; style: string; order?: string[] }
  extra?: (rows: Row[]) => [string, string, string]
}
const select = (key: string, label: string, options: string[]): Field => ({key, label, options})
const text = (key: string, label: string, optional = false): Field => ({ key, label, optional })
const num = (key: string, label: string, min = 0, max = 999, step = 1): Field => ({ key, label, min, max, step })
const seconds = (key: string, label: string, min = 0) => num(key, label, min, 7200, .01)
const count = (label: string, yes: (r: Row) => boolean, pending = (r: Row) => r.outcome === 'Unresolved', eligible = (_r: Row) => true) => (rows: Row[]) => {
  const relevant = rows.filter(eligible)
  const resolved = relevant.filter(r => !pending(r))
  return fraction(label, resolved.filter(yes).length, resolved.length, relevant.length - resolved.length)
}
const sum = (rows: Row[], key: string) => rows.reduce((n, r) => n + Number(r[key]), 0)
const average = (values: number[]) => values.length ? +(values.reduce((a,b) => a+b,0) / values.length).toFixed(2) + ' s' : '—'
const unique = (rows: Row[], key: string, value: string) => rows.some(r => r[key].toLowerCase() === value.toLowerCase())
const halves = select('half','Half',['First','Second'])
const leftRight = ['Left','Centre','Right']
const lanes = ['Short left','Short centre','Short right','Deep left','Deep centre','Deep right']
const score = (r: Row, prefix: string) => r[prefix + 'Us'] + '–' + r[prefix + 'Them']
const no = () => false
function raidIssue(r: Row, rows: Row[]) {
  const a = +r.afterUs - +r.beforeUs
  const b = +r.afterThem - +r.beforeThem
  const index = rows.indexOf(r)
  const prev = rows[index-1]
  if (prev && (score(prev,'after') !== score(r,'before') || (r.half === 'First' && prev.half === 'Second'))) return 'Check the previous raid and half'
  if (a < 0 || b < 0 || (r.outcome === 'Scored' && a <= 0) || (r.outcome === 'Empty' && (a || b)) || (r.outcome === 'Conceded' && (a || b <= 0))) return 'Outcome disagrees with the score change'
  return ''
}
function boutIssue(r: Row) {
  return +r.first + +r.second === +r.total && +r.otherFirst + +r.otherSecond === +r.otherTotal ? '' : 'Period totals differ from the official result'
}

export const ledgers: Record<string, Ledger> = {
  basketball: {
    title: 'Rebound control', noun: 'miss', rule: 'Tag the first team to control each missed shot. Dead balls are excluded from the rebound rate.',
    fields: [text('lineup','Lineup'), select('area','Shot area',['Left wing','Paint','Right wing','Top of key']),select('outcome','First control',['Offence','Defence','Dead ball','Unresolved'])],
    sample: [['Blue','Paint','Offence'],['Gold','Left wing','Defence'],['Blue','Right wing','Dead ball'],['Blue','Top of key','Defence'],['Gold','Paint','Offence']],
    metric: count('Offensive rebounds', r => r.outcome === 'Offence', undefined, r => r.outcome !== 'Dead ball'), group:'lineup', chart:'Rebounds by lineup',
    visual:{key:'area',style:'basket'}, extra:rows => ['Dead balls',String(rows.filter(r => r.outcome === 'Dead ball').length),'Excluded from rate'],
  },
  hockey: {
    title:'Circle entries', noun:'entry', rule:'Link one first reception to each possession entering the circle. Review control before counting an entry as successful.',
    fields:[text('possession','Possession ID'), select('side','Entry side',leftRight),text('receiver','Receiver',true),select('outcome','Reception',['Controlled','Lost','Unresolved'])],
    sample:[['P01','Left','Ria','Controlled'],['P02','Centre','Aditi','Controlled'],['P03','Right','','Lost'],['P04','Left','Ria','Lost'],['P05','Right','Diya','Controlled']],
    metric:count('Controlled entries',r => r.outcome === 'Controlled'), group:'side',chart:'First reception by side',visual:{key:'side',style:'circle'},
    check:(r,rows) => unique(rows,'possession',r.possession) ? 'This possession already has an entry. Edit the original.' : r.outcome === 'Controlled' && !r.receiver ? 'Identify the player who controlled the reception.' : '',
  },
  swimming: {
    title:'Wall-touch pacing',noun:'length',rule:'Enter one elapsed length time per wall touch. Only compare lengths with the same stroke, pool, start and rest.',
    fields:[select('stroke','Stroke',['Freestyle','Backstroke','Breaststroke','Butterfly']),select('pool','Pool length',['25 m','50 m']),select('start','Start',['Push','Dive','In water']),seconds('rest','Rest before (s)'),seconds('duration','Length time (s)',.01)],
    sample:[['Freestyle','25 m','Push','15','18.46'],['Freestyle','25 m','Push','15','18.81'],['Freestyle','25 m','Push','15','19.24'],['Freestyle','25 m','Push','15','19.07']],
    metric:rows => {
      const matched = rows.length && rows.every(r => ['stroke','pool','start','rest'].every(k => r[k] === rows[0][k]))
      return {label:'Mean length',value:matched ? average(rows.map(r => +r.duration)) : rows.length ? 'Mixed' : '—',count:rows.length,total:rows.length,pending:0,achieved:null}
    }, group:'duration',chart:'Wall touches in recorded order',
    extra:rows => ['Distance',rows.reduce((n,r) => n + parseInt(r.pool),0) + ' m',new Set(rows.map(r => [r.stroke,r.pool,r.start,r.rest].join())).size > 1 ? 'Review mixed conditions' : 'Known pool lengths'],
  },
  volleyball: {
    title:'Reception by rotation',noun:'serve',rule:'Choose the receiving rotation and group once per serve. Record whether the first pass reached the marked setting area.',
    fields:[select('rotation','Rotation',['R1','R2','R3','R4','R5','R6']),text('server','Server'),text('group','Receiving group'),select('outcome','Setting area',['Reached','Missed','Unresolved'])],
    sample:[['R1','Tara','Blue','Reached'],['R1','Tara','Blue','Reached'],['R2','Ira','Gold','Missed'],['R2','Ira','Gold','Unresolved'],['R3','Tara','Blue','Missed']],
    metric:count('Usable first passes',r => r.outcome === 'Reached'), group:'rotation',chart:'First passes by rotation',
    visual:{key:'rotation',style:'rotation',order:['R4','R3','R2','R5','R6','R1']},
  },
  gymnastics: {
    title:'Routine transitions',noun:'transition',rule:'Tag the start and end of each transition in seconds from the start of the routine. Planned holds remain intentional.',
    fields:[text('attempt','Attempt ID'),text('from','Previous element'),text('to','Next element'),seconds('start','Start time (s)'),seconds('end','End time (s)',.01),select('outcome','Coach observation',['Continuous','Planned hold','Interrupted','Unresolved'])],
    sample:[['A1','Balance','Turn','2.2','3.1','Continuous'],['A1','Turn','Finish','6','8.5','Interrupted'],['A2','Balance','Turn','2.1','3','Continuous'],['A2','Turn','Finish','6','8','Planned hold']],
    metric:count('Uninterrupted transitions',r => r.outcome !== 'Interrupted'),group:'attempt',chart:'Transition continuity by attempt',
    check:(r,all) => +r.end <= +r.start ? 'The end must follow the start.' : all.some(x => x.attempt === r.attempt && +x.start < +r.end && +x.end > +r.start) ? 'Two transitions in one attempt cannot overlap.' : '',
    extra:rows => ['Mean duration',average(rows.map(r => +r.end - +r.start)),'Includes planned holds'],
  },
  'table-tennis': {
    title:'Return placement',noun:'return',rule:'Pick the intended zone on the receiving half. Faults count as misses. A hidden bounce stays unresolved.',
    fields:[select('pattern','Serve pattern',['Short','Long','Mixed']),select('zone','Intended zone',lanes),select('outcome','Observed return',['In zone','Elsewhere','Fault','Unresolved'])],
    sample:[['Short','Deep right','In zone'],['Short','Deep right','Elsewhere'],['Long','Short left','Fault'],['Long','Short left','In zone'],['Mixed','Deep centre','Unresolved']],
    metric:count('In-zone returns',r => r.outcome === 'In zone'),group:'pattern',chart:'Return success by serve pattern',visual:{key:'zone',style:'table'},
  },
  kabaddi: {
    title:'Raid ledger',noun:'raid',rule:'Enter the official score on both sides of each raid, in match order. Inconsistent records remain open for scorer review.',
    fields:[halves, text('raider','Raider'),num('beforeUs','Our score before'),num('beforeThem','Their score before'),num('afterUs','Our score after'),num('afterThem','Their score after'),select('outcome','Official outcome',['Scored','Empty','Conceded','Unresolved'])],
    sample:[['First','Neel','0','0','1','0','Scored'],['First','Avi','1','0','1','1','Conceded'],['Second','Neel','1','1','1','1','Empty'],['Second','Avi','1','1','3','1','Scored']],
    metric:rows => count('Scoring raids',r => r.outcome === 'Scored',r => r.outcome === 'Unresolved' || !!raidIssue(r,rows))(rows),
    group:'half',chart:'Scoring raids by half',flag:raidIssue,
    extra:rows => ['Latest score', rows.length ? score(rows[rows.length-1],'after') : '—', 'Our team · Opponent'],
  },
  handball: {
    title:'Fast-break outcomes',noun:'transition',rule:'Start at the confirmed regain. Keep turnovers and stalled breaks in the denominator. Only shots contribute to time to shot.',
    fields:[text('unit','Transition group'),select('regain','Regain',['Save','Interception','Loose ball']),seconds('start','Regain time (s)'),seconds('end','End time (s)',.01),select('outcome','Ending',['Shot','Turnover','Stalled','Unresolved'])],
    sample:[['Blue','Save','23','27.5','Shot'],['Gold','Loose ball','125','130','Turnover'],['Blue','Interception','141','147.2','Shot'],['Gold','Save','230','242','Stalled']],
    metric:count('Breaks with a shot',r => r.outcome === 'Shot'),group:'unit',chart:'Shots by transition group',
    check:r => +r.end <= +r.start ? 'The ending must follow the regain.' : '',
    extra:rows => ['Mean time to shot',average(rows.filter(r => r.outcome === 'Shot').map(r => +r.end - +r.start)),'Confirmed shots only'],
  },
  wrestling: {
    title:'Bout progression',noun:'bout',rule:'Transcribe period points and the published result. A mismatch stays visible until a reviewer amends the record.',
    fields:[text('bout','Bout ID'),seconds('elapsed','Bout time (s)',.01),num('first','Our period 1'),num('otherFirst','Their period 1'),num('second','Our period 2'),num('otherSecond','Their period 2'),num('total','Our official total'),num('otherTotal','Their official total')],
    sample:[['B01','360','2','0','2','1','4','1'],['B02','360','0','3','2','1','2','5']],
    metric:rows => fraction('Reconciled bouts',rows.filter(r => !boutIssue(r)).length,rows.length,rows.filter(r => boutIssue(r)).length),
    group:'bout',chart:'Period points · Our team',flag:boutIssue,check:(r,rows) => unique(rows,'bout',r.bout) ? 'This bout is already recorded. Amend the period scores instead.' : '',
  },
  boxing: {
    title:'Supervised practice schedule',noun:'round',rule:'Keep rest separate from supervised round time. Record a reason for each shortened round.',
    fields:[num('round','Round number',1,99),seconds('plan','Planned time (s)',.01),seconds('actual','Completed time (s)'),seconds('rest','Rest after (s)'),text('reason','Interruption note',true)],
    sample:[['1','120','120','60',''],['2','120','90','60','Session paused'],['3','120','120','0','']],
    metric:count('Rounds completed',r => +r.actual >= +r.plan,no),group:'round',chart:'Completed time against plan',
    check:(r,rows) => unique(rows,'round',r.round) ? 'This round is already logged.' : +r.actual < +r.plan && !r.reason ? 'Include the reason for the shortened round.' : '',
    extra:rows => ['Supervised time',sum(rows,'actual') + ' s',sum(rows,'rest') + ' s rest recorded separately'],
  },
  judo: {
    title:'Official bout review',noun:'record',rule:'One official entry per bout ID. Check recorded scores and penalties against the source sheet before marking the bout reviewed.',
    fields:[text('bout','Bout ID'),seconds('time','Official time (s)'),text('score','Official score'),num('penalties','Penalties',0,99),text('sheet','Source sheet reference'),select('review','Review status',['Pending','Verified','Disputed'])],
    sample:[['J01','86','1–0','1','Sheet 04','Verified'],['J02','174','0–1','2','Sheet 05','Pending'],['J03','115','1–0','0','Sheet 06','Verified']],
    metric:rows => fraction('Verified bouts',rows.filter(r => r.review === 'Verified').length,rows.length,rows.filter(r => r.review !== 'Verified').length),
    group:'review',chart:'Review status by bout',check:(r,rows) => unique(rows,'bout',r.bout) ? 'This bout already has a record. Update the original entry.' : '',
    flag:r => r.review === 'Verified' ? '' : 'Compare with the official sheet',
  },
  archery: {
    title:'Season record coverage',noun:'meet',rule:'Attendance and official results are independent. Leave an unpublished score blank, even if the athlete attended.',
    fields:[text('meet','Meet reference'),select('attendance','Attendance',['Present','Absent']),{...num('score','Published score',0,99999),optional:true,when:r => r.attendance === 'Present'}, {...text('source','Result reference',true),when:r => r.attendance === 'Present'}],
    sample:[['Meet 01','Present','538','Sheet 1'],['Meet 02','Absent','',''],['Meet 03','Present','',''],['Meet 04','Present','550','Sheet 4']],
    metric:rows => { const attended = rows.filter(r => r.attendance === 'Present'); const missing = attended.filter(r => !r.score).length
      return fraction('Published scores',attended.length - missing,attended.length,missing) },
    group:'attendance',chart:'Attendance and score coverage',flag:r => r.attendance === 'Present' && !r.score ? 'Awaiting publication' : '',
    check:(r,rows) => unique(rows,'meet',r.meet) ? 'This meet already exists. Edit the existing result.' : r.score && !r.source ? 'Provide the source of the official score.' : '',
    extra:rows => ['Attendance',rows.filter(r => r.attendance === 'Present').length + '/' + rows.length,'Meets attended'],
  },
}

export function exampleRows(config: Ledger) {
  return config.sample.map(values => Object.fromEntries(config.fields.map((f,i) => [f.key,values[i]])) as Row)
}
export function errors(config: Ledger, row: Row, other: Row[]) {
  for (const f of config.fields) {
    const v = row[f.key]
    if (typeof v !== 'string') return 'Missing field'
    if (f.when && !f.when(row)) { if (v) return 'Remove the unused value.'; continue }
    if (!v.trim() && f.optional) continue
    if (!v.trim() || v.length > 100) return 'Enter ' + f.label.toLowerCase() + '.'
    if (f.options && !f.options.includes(v)) return 'Select a valid ' + f.label.toLowerCase() + '.'
    if (f.min !== undefined && (!Number.isFinite(+v) || +v < f.min || +v > (f.max ?? Infinity) || (f.step === 1 && !Number.isInteger(+v)))) return 'Check ' + f.label.toLowerCase() + '.'
  }
  return config.check?.(row,other) ?? ''
}

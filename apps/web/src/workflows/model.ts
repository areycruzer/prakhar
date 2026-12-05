export type Lang = 'en' | 'hi'
export type Text = (english:string, hindi:string) => string
export type Fields = Record<string,string>
export type Person = { id:string; name:string; sport:string; coach:string; age:string; site:string; metric:string; unit:string; max?:number; lower?:boolean; protocol:string }
export type Session = { id:string; who:string; day:string; value:number; protocol:string; note:string; source?:string; splits?:number[] }
export type Goal = { id:string; who:string; baseline:string; due:string; target:number; coach:string; cue:string; cueHi?:string; minutes:number; decision?:string; reviewed?:string; note?:string; retest?:string }
export type Training = { id:string; who:string; goal:string; day:string; planned:number; actual?:number; note:string; attendance:string; coach:string }
export type Competition = { id:string; who:string; day:string; event:string; level:string; round:string; result:string; unit:string; place:string; field:string; conditions:string; status:string; source:string; verified?:string }
export type Review = { id:string; who:string; action:string; owner:string; note:string; day:string; due:string; observations:string[] }
export type Ticket = { id:string; who:string; opened:string; dates:string; planned:number; accessible:number; attended:number; request:string; owner:string; due:string; status:'reported'|'offered'|'closed'; offer?:string; used?:string; history:string[]; repair?:string }
export type Setup = { id:string; who:string; day:string; task:string; config:Fields; view:Fields; approved:boolean }
export type Adaptive = { id:string; who:string; setup:string; day:string; value:number; unit:string; assessor:string; note:string; cycles?:number[] }
export type Attempt = { id:string; who:string; day:string; station:string; sport:string; assessor:string; method:string; surface:string; protocol:string; details:Fields; status:string; value:number|null; note:string; revision:number; reason:string; time:string }
export type StationGoal = { reference:string; revision:number; target:number; baseline:number; due:string; cue:string; owner:string; day:string }
export type DB = {
  assessmentGoals?:StationGoal[];
  people:Person[]; current:string; sessions:Session[]; goals:Goal[]; practice:Training[]; competitions:Competition[];
  reviews:Review[]; setups:Setup[]; adaptive:Adaptive[]; tickets:Ticket[]; attempts:Attempt[];
  station:string; spoken:boolean; large:boolean; contrast:boolean; site:string; assessor:string; lastSaved?:string
}
export const sports = ['Badminton','Cricket','Athletics','Football','Hockey','Swimming','Volleyball','Gymnastics','Table tennis','Basketball','Kabaddi','Wrestling','Boxing','Handball','Judo','Archery','Para athletics']
export const uid = () => globalThis.crypto?.randomUUID?.() || Date.now().toString(36) + Math.random().toString(36).slice(2)
export function today(n=0) {
  const now = new Date()
  now.setDate(now.getDate()+n)
  return [now.getFullYear(), String(now.getMonth()+1).padStart(2,'0'),String(now.getDate()).padStart(2,'0')].join('-')
}
export function showDate(date:string, lang:Lang='en') {
  return date ? new Date(date+'T12:00:00').toLocaleDateString(lang+'-IN',{day:'numeric',month:'short',year:'numeric'}) : '—'
}
export const round = (n:number) => Math.round(n*1000)/1000
export const score = (p:Person,n:number) => p.max ? round(n)+'/'+p.max : round(n)+' '+p.unit
export function report(db:DB,p:Person,g?:Goal) {
  const goal = g ?? db.goals.find(it=>it.who===p.id)
  const all = db.sessions.filter(s=>s.who===p.id).sort((a,b)=>a.day.localeCompare(b.day))
  const base = all.find(s=>s.id===goal?.baseline)
  const protocol = base?.protocol ?? p.protocol
  const series = all.filter(s=>s.protocol===protocol)
  const last = series[series.length-1]
  const retest = goal && base ? series.find(s=>s.id===goal.retest && s.day>=base.day && s.id!==base.id) : undefined
  const met = retest && goal ? (p.lower ? retest.value<=goal.target : retest.value>=goal.target) : undefined
  const best = series.length ? (p.lower ? Math.min : Math.max)(...series.map(s=>s.value)) : undefined
  const work = db.practice.filter(a=>a.who===p.id && a.goal===goal?.id)
  return {goal,all,base,protocol,series,last,retest,met,best,work}
}
export const statusName = (t:Text,s:string) => ({
  reported:t('Reported','दर्ज'),offered:t('Alternative offered','विकल्प मिला'),closed:t('Use confirmed','उपयोग की पुष्टि'),
  confirm:t('Confirmed','पुष्टि हुई'), review:t('Needs review','समीक्षा बाकी'), invalid:t('Invalid','अमान्य'),
  absent:t('Absent','अनुपस्थित'),declined:t('Declined','अस्वीकृत'),inaccessible:t('Inaccessible','पहुँच बाधित'),
  unavailable:t('Equipment unavailable','उपकरण उपलब्ध नहीं'), incomplete:t('Incomplete','अधूरा'), continue:t('Continue','जारी रखें'),
  change:t('Change plan','योजना बदलें'),close:t('Closed','बंद'),repeat:t('Repeat assessment','दोबारा आकलन'),
  invite:t('Invite to review','समीक्षा का निमंत्रण'),wait:t('Wait','प्रतीक्षा'),nominate:t('Nominate','नामांकन'),
  attended:t('Attended','उपस्थित'),partial:t('Shortened','कम अवधि'), verified:t('Verified','सत्यापित'),pending:t('Unverified','असत्यापित'),
  withdrawn:t('Withdrawn','नाम वापस'), dq:t('Disqualified','अयोग्य'),support:t('Support assigned','सहायता सौंपी गई'),
  followup:t('Follow-up recorded','अनुवर्ती समीक्षा दर्ज')
} as Record<string,string>)[s] ?? s
export function seed():DB {
  const people:Person[] = [
    {id:'asha',name:'Asha Verma',sport:'Badminton',coach:'R. Singh',age:'U17',site:'Lucknow',metric:'On-time returns',unit:'returns',max:10,protocol:'Six corners · fixed feeds · marked base · 1.00 s'},
    {id:'kabir',name:'Kabir Khan',sport:'Cricket',coach:'A. Kumar',age:'U17',site:'Lucknow',metric:'Target-zone deliveries',unit:'hits',max:12,protocol:'12 deliveries · fixed target · first bounce'},
    {id:'meera',name:'Meera Patel',sport:'Athletics',coach:'P. Rai',age:'U19',site:'Lucknow',metric:'800 m lap gap',unit:'s',lower:true,protocol:'800 m · two 400 m laps · stopwatch'},
    {id:'noor',name:'Noor Ali',sport:'Para athletics',coach:'P. Rai',age:'U19',site:'Lucknow',metric:'20 m course time',unit:'s',lower:true,protocol:'20 m · level track · chair A · standing clock'},
  ]
  const sessions:Session[] = []
  function row(who:string,day:string,value:number,note:string,splits?:number[]) {
    const p=people.find(x=>x.id===who)!
    sessions.push({id:who+day,who,day,value,note,protocol:p.protocol,splits,source:p.coach})
  }
  row('asha','2026-11-06',6,'Baseline · ten valid feeds')
  row('asha','2026-11-13',8,'Two late returns to base')
  row('asha','2026-11-20',9,'Same order and cadence')
  row('kabir','2026-11-09',6,'Agreed target boundary')
  row('kabir','2026-11-16',7,'Corrected from 8/12 after a boundary review. All twelve deliveries retained.')
  row('meera','2026-11-08',12,'Two laps · 160 s',[74,86])
  row('meera','2026-11-22',4,'Two laps · 160 s',[78,82])
  row('noor','2026-11-12',9.8,'Witnessed stopwatch time')
  const goal = (who:string,target:number,cue:string,cueHi:string,due:string) => {
    const results = sessions.filter(s=>s.who===who)
    return {id:who+'-plan',who,baseline:results[0].id,target,coach:people.find(p=>p.id===who)!.coach,cue,cueHi,due,minutes:30,retest:results[1]?.id}
  }
  const goals:Goal[]=[
    goal('asha',8,'Review the first recovery step after contact. Repeat the same feed order.','संपर्क के बाद वापसी का पहला कदम देखें। उसी क्रम में अभ्यास दोहराएँ।','2026-11-20'),
    goal('kabir',8,'Repeat twelve deliveries with the same target boundaries.','उसी लक्ष्य क्षेत्र के साथ बारह गेंदें फिर से दर्ज करें।','2026-12-08'),
    {...goal('meera',5,'Compare lap times alongside total time.','कुल समय के साथ दोनों चक्करों का समय देखें।','2026-11-22'),decision:'close',reviewed:'2026-11-23',note:'Pacing goal met.'},
    goal('noor',9.5,'Confirm access and repeat the same course with the same setup.','पहुँच की पुष्टि करें और उसी व्यवस्था में दोबारा समय लें।','2026-12-04')
  ]
  goals[0].retest='asha2026-11-20'
  return {
    people,current:'asha',sessions,goals,station:'jump',spoken:true,large:false,contrast:false,assessor:'R. Singh',site:'Lucknow',
    practice:[{id:'p1',who:'asha',day:'2026-11-17',goal:'asha-plan',planned:30,actual:25,attendance:'partial',note:'Court booking ended early',coach:'R. Singh'}],
    competitions:[{id:'c1',who:'asha',day:'2026-11-24',event:'Lucknow Open · singles',level:'District',round:'Quarter-final',result:'21–18, 21–16',unit:'points',place:'',field:'16',conditions:'Indoor court',source:'Demo result sheet 04',status:'verified',verified:'2026-11-25'}],
    reviews:[],setups:[],adaptive:[],
    tickets:[{id:'A17',who:'noor',opened:'2026-11-24',dates:'12, 14, 17, 19 Nov 2026',planned:12,accessible:8,attended:8,request:'Accessible training area closed. Arrange a replacement space with a step-free route.',owner:'S. Gupta',due:'2026-12-03',status:'reported',history:['2026-11-24 · Reported by Noor']}],
    assessmentGoals:[{reference:'demo-jump-0',revision:1,target:200,baseline:180,due:'2026-12-11',cue:'Repeat on the same mat with the nearer heel reference.',owner:'R. Singh',day:'2026-11-06'}],
    attempts:[196,200,198].map((value,i)=>({id:'demo-jump-'+i,who:'asha',day:'2026-11-18',station:'jump',sport:'Badminton',assessor:'R. Singh',method:'Tape',surface:'Indoor mat',protocol:'Training v1',details:{mark:'Nearer heel',line:'Clear'},status:'confirm',value,note:'Witnessed attempt '+(i+1),revision:1,reason:'',time:'2026-11-18T10:0'+i+':00+05:30'}))
  }
}

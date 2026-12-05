import { lazy, Suspense, useEffect, useRef, useState } from 'react'
import { Activity, ArrowLeft, ArrowRight, ArrowUpRight, AudioLines, Aperture, CalendarDays, ChevronsUpDown, CircleHelp, ClipboardList, Dumbbell, Globe2, House, LayoutGrid, Menu, MonitorPlay, RefreshCw, ScanLine, Search, Settings, ShieldCheck, Target, Timer, UsersRound, WifiOff, X } from 'lucide-react'

const SportWorkspace = lazy(() => import('./sports/SportWorkspace'))
const Workflows = lazy(() => import('./workflows/Workflows'))
const Studio = lazy(() => import('./studio/Studio'))
const Calibration = lazy(() => import('./calibration/Calibration'))
const Demo = lazy(() => import('./demo/Demo'))
const Tracking = lazy(() => import('./tracking/Tracking'))
const SyncDesk = lazy(() => import('./sync/SyncDesk'))
const Sports = lazy(() => import('./Sports'))
const names = {
  today: 'Overview', sports: 'Sports explorer', studio: 'Gati Lab', athlete: 'Athletes',
  coach: 'Coaching', fitness: 'Assessment day', samarth: 'Samarth', officials: 'Officials',
  settings: 'Settings', sync: 'Review sync', calibration: 'Floor calibration', tracking: 'Tracking review', demo: 'Presentation',
}
type Page = keyof typeof names
type Lang = 'en' | 'hi'
type NavItem = [Page, string, typeof House]
const main: NavItem[] = [['today', 'अवलोकन', House], ['sports', 'खेल चुनें', LayoutGrid], ['studio', 'गति लैब', ScanLine], ['calibration', 'फ़र्श माप', Aperture], ['tracking', 'ट्रैकिंग समीक्षा', Activity], ['fitness', 'आकलन', ClipboardList]]
const team: NavItem[] = [['athlete', 'खिलाड़ी', UsersRound], ['coach', 'प्रशिक्षण', Target], ['samarth', 'समर्थ', ShieldCheck], ['officials', 'अधिकारी', Activity]]
const featured = [
  { id: 'athletics', name: 'Athletics', prompt: 'Review 800 m pacing', mark: '12 s → 4 s', icon: Timer, tone: 'cyan' },
  { id: 'badminton', name: 'Badminton', prompt: 'Review late returns to base', mark: '8 / 10', icon: Aperture, tone: 'lime' },
  { id: 'cricket', name: 'Cricket', prompt: 'Resolve a disputed delivery', mark: '8 / 12', icon: Target, tone: 'peach' },
  { id: 'football', name: 'Football', prompt: 'Review press escapes', mark: '7 / 10', icon: Activity, tone: 'blue' },
]
const validSportIds = new Set(['athletics','badminton','cricket','football','basketball','hockey','swimming','volleyball','gymnastics','table-tennis','kabaddi','handball','wrestling','boxing','judo','archery'])

function currentRoute() {
  const [page, sub] = location.hash.slice(1).split('/')
  return {
    page: Object.hasOwn(names, page) ? page as Page : 'today' as Page,
    sport: validSportIds.has(sub) ? sub : '',
  }
}

function getPreference(key: string) {
  try { return localStorage.getItem(key) } catch { return null }
}

function persistPreference(key: string, value: string) {
  try { localStorage.setItem(key, value) } catch { /* session preference is still applied */ }
}

function Brand() {
  return <><span className="brand-mark"><AudioLines size={24} strokeWidth={2.8} /></span><span><strong>Prakhar<span className="brand-dot">.</span></strong><small>Khel Pratibha Lab</small></span></>
}

function featuredMetrics() {
  return Object.fromEntries(featured.map(({id,mark})=>{
    try{
      const result=JSON.parse(localStorage.getItem('prakhar:sport-summary:'+id)??'null') as {value?:unknown}|null
      return [id,typeof result?.value==='string'?result.value:mark]
    }catch{return [id,mark]}
  }))
}

function Overview({ language }: { language: Lang }) {
  const hindi = language === 'hi'
  const [marks,setMarks]=useState(featuredMetrics)
  useEffect(()=>{
    const update=()=>setMarks(featuredMetrics())
    addEventListener('prakhar:sport-update',update)
    addEventListener('storage',update)
    return ()=>{removeEventListener('prakhar:sport-update',update);removeEventListener('storage',update)}
  },[])
  return <div className="overview">
    <div className="page-intro"><div><div className="eyebrow">PRAKHAR ACADEMY <span> / </span> DEMO</div><h1>{hindi ? 'आज का प्रशिक्षण' : 'Training overview'}</h1><p>{hindi ? 'आज के सत्र और अगली तैयारी।' : 'Today’s sessions, reviews and follow-ups across your academy.'}</p></div><a className="primary-button" href="#studio"><ScanLine size={17} /> {hindi ? 'कैमरा खोलें' : 'Open capture studio'}</a></div>
    <div className="overview-lead">
      <section className="cover-card" aria-label="Performance studio">
        <div className="cover-inner"><span className="cover-tag"><span className="status-light" /> PERFORMANCE STUDIO</span>
          <h2>{hindi ? 'हर हरकत को समझें।' : 'See the movement.'}</h2>
          <p>{hindi ? 'वीडियो रिकॉर्ड करें और फ्रेम की समीक्षा करें।' : 'Capture a session, inspect the frame and compare movement in replay.'}</p>
          <a href="#studio" className="cover-link">{hindi ? 'स्टूडियो खोलें' : 'Explore the studio'} <ArrowUpRight size={16} /></a>
        </div>
      </section>
      <section className="focus-panel">
        <div className="focus-header"><div className="tile-icon lime"><CalendarDays size={19}/></div><span className="label">SESSION QUEUE</span></div>
        <h2>{hindi ? 'अगली कार्रवाई' : 'What needs a look'}</h2>
        <a className="focus-row" href="#sports/cricket"><span><b>Disputed delivery</b><small>Kabir · Cricket</small></span><ArrowUpRight size={17}/></a>
        <a className="focus-row" href="#sports/badminton"><span><b>Recovery retest</b><small>Asha · Badminton</small></span><ArrowUpRight size={17}/></a>
        <a className="focus-row" href="#samarth"><span><b>Accessible venue</b><small>Noor · Samarth</small></span><ArrowUpRight size={17}/></a>
      </section>
    </div>
    <div className="section-title"><div><h2>{hindi ? 'खेल कार्यस्थल' : 'Sport workspaces'}</h2><p>Open the relevant evidence and pick up where the coach left off.</p></div><a className="text-link" href="#sports">All 16 sports <ArrowRight size={16}/></a></div>
    <div className="dashboard-sports">{featured.map(({ id,name,prompt,icon: Icon,tone }) =>
      <a className={'sport-tile '+tone} href={'#sports/'+id} key={id}>
        <div className="sport-tile-top"><span className={'tile-icon '+tone}><Icon size={20} /></span><ArrowUpRight size={17} /></div>
        <span className="sport-value">{marks[id]}</span><b>{name}</b><small>{prompt}</small>
      </a>)}</div>
    <section className="facility-banner"><span className="tile-icon lime"><ShieldCheck size={19}/></span><div><h3>Training access</h3><p>Noor attended all eight accessible sessions. Review the four that the venue could not support.</p></div><a href="#samarth" className="text-link">Review access <ArrowRight size={16}/></a></section>
  </div>
}

function SearchPanel({ close }: { close: () => void }) {
  const [filter, setFilter] = useState('')
  const input = useRef<HTMLInputElement>(null)
  useEffect(() => { input.current?.focus() }, [])
  const all = [...Object.entries(names).map(([id,name])=>({id,name})), ...[...validSportIds].map(id=>({id:'sports/'+id,name:id.replaceAll('-', ' ')}))]
  const matches = all.filter(({name})=>name.toLowerCase().includes(filter.trim().toLowerCase()))
  return <div className="modal-backdrop" onClick={close}><div className="search-panel" role="dialog" aria-modal="true" aria-label="Find a workspace" onClick={e=>e.stopPropagation()}>
    <div className="search-input"><Search size={20}/><input ref={input} value={filter} onChange={e=>setFilter(e.target.value)} placeholder="Find a sport or workspace" onKeyDown={e=>{if(e.key==='Escape') close()}}/><button className="icon-button" onClick={close} aria-label="Close search"><X size={18}/></button></div>
    <div className="search-results">{matches.length?matches.map(({id,name})=><a key={id} href={'#'+id} onClick={close}>{name}<ArrowUpRight size={15}/></a>):<p>No matching workspaces.</p>}</div>
  </div></div>
}

export default function App() {
  const [route, setRoute] = useState(currentRoute)
  const [search, setSearch] = useState(false)
  const [mobileMenu, setMobileMenu] = useState(false)
  const [online, setOnline] = useState(navigator.onLine)
  const [language, setLanguage] = useState<Lang>(()=>getPreference('prakhar.language')==='hi'?'hi':'en')
  useEffect(()=>{
    const onRoute = () => {setRoute(currentRoute());setMobileMenu(false);window.scrollTo(0,0)}
    const onConnection = () => setOnline(navigator.onLine)
    const onKey = (e: KeyboardEvent) => { if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase()==='k') {e.preventDefault();setSearch(v=>!v)} if (e.key==='Escape') {setSearch(false);setMobileMenu(false)}}
    addEventListener('hashchange',onRoute);addEventListener('online',onConnection);addEventListener('offline',onConnection);addEventListener('keydown',onKey)
    return ()=>{removeEventListener('hashchange',onRoute);removeEventListener('online',onConnection);removeEventListener('offline',onConnection);removeEventListener('keydown',onKey)}
  },[])
  useEffect(()=> { document.documentElement.lang=language; persistPreference('prakhar.language',language) },[language])
  const nav=(items:NavItem[])=>items.map(([page,hi,Icon])=><a key={page} href={'#'+page} className={route.page===page?'selected':''} aria-current={route.page===page?'page':undefined}><Icon size={19}/><span>{language==='hi'?hi:names[page]}</span>{route.page===page&&<span className="nav-dot"/>}</a>)
  return <div className="app-frame">
    {mobileMenu&&<button className="mobile-backdrop" onClick={()=>setMobileMenu(false)} aria-label="Close navigation"/>}
    <aside className={'sidebar'+(mobileMenu?' open':'')}><a className="brand" href="#today"><Brand/></a>
      <div className="academy-chip"><span className="academy-icon"><Dumbbell size={17}/></span><span><b>Academy workspace</b><small>Uttar Pradesh · Demo</small></span><ChevronsUpDown size={14}/></div>
      <nav aria-label="Main navigation"><div className="nav-group">{language==='hi'?'कार्यस्थल':'WORKSPACE'}</div>{nav(main)}<div className="nav-group spaced">{language==='hi'?'विकास':'DEVELOPMENT'}</div>{nav(team)}</nav>
      <div className="sidebar-end"><nav aria-label="Settings">{nav([['demo','प्रस्तुति',MonitorPlay],['sync','सिंक',RefreshCw],['settings','सेटिंग्स',Settings]])}</nav><a href="#settings" className="account"><span>PS</span><div><b>Prakhar staff</b><small>Demo workspace</small></div><CircleHelp size={17}/></a></div>
    </aside>
    <div className="app-work">
      <header className="topbar"><div className="crumb"><button aria-label="Open navigation" className="icon-button mobile-open" onClick={()=>setMobileMenu(v=>!v)}><Menu size={22}/></button><span>Academy</span><span>/</span><b>{names[route.page]}</b></div>
      <div className="top-actions"><span className="connection">{online?<span className="status-light"/>:<WifiOff size={15}/>} {online?'Local workspace':'Offline'}</span><button className="top-action" onClick={()=>setSearch(true)} aria-label="Search workspaces"><Search size={18}/><span>Search</span><kbd>⌘ K</kbd></button><button className="top-action language" onClick={()=>setLanguage(v=>v==='en'?'hi':'en')} aria-label="Switch language"><Globe2 size={16}/>{language==='en'?'EN':'हिंदी'}</button></div></header>
      <main className={'app-content '+(route.page==='studio'?'studio-content':'')} id="main-content"><Suspense fallback={<p role="status" className="loading">Opening workspace…</p>}>
        {route.page==='today'?<Overview language={language}/>:route.page==='sports'?(route.sport?<><a className="back-link" href="#sports"><ArrowLeft size={17}/> Sports explorer</a><SportWorkspace key={route.sport} sportId={route.sport}/></>:<Sports/>):route.page==='studio'?<Studio/>:route.page==='calibration'?<Calibration/>:route.page==='tracking'?<Tracking/>:route.page==='demo'?<Demo language={language}/>:route.page==='sync'?<SyncDesk language={language}/>:<Workflows key={route.page} page={route.page} language={language}/>}
      </Suspense></main>
    </div>
    {search&&<SearchPanel close={()=>setSearch(false)}/>}
  </div>
}

import { useState } from 'react'
import { Activity, ArrowUpRight, CircleDot, Dumbbell, Goal, Waves } from 'lucide-react'
import { catalog } from './sports/catalog'

const symbols = [Activity, CircleDot, Goal, Waves, Dumbbell]
export default function Sports() {
  const [query,setQuery]=useState('')
  const [category,setCategory]=useState('')
  const categories=[...new Set(catalog.map(sport=>sport.category))]
  const visible=catalog.filter(s=>(!category||s.category===category)&&[s.name,s.description,s.facility].join(' ').toLowerCase().includes(query.toLowerCase().trim()))
  return <><div className="page-intro"><div><div className="eyebrow">SPORT-SPECIFIC TOOLS</div><h1>Sports explorer</h1><p>Open a sport to log a session, inspect a result and compare progress.</p></div></div>
    <div className="sport-filters"><input value={query} onChange={e=>setQuery(e.target.value)} aria-label="Search sports" placeholder="Search sports"/><select value={category} onChange={e=>setCategory(e.target.value)} aria-label="Filter by category"><option value="">All sports</option>{categories.map(c=><option key={c}>{c}</option>)}</select></div>
    <div className="sports-grid">{visible.map((s,i)=>{const Icon=symbols[i%symbols.length];return <a className="catalog-tile" href={'#sports/'+s.id} key={s.id}><div className="sport-tile-top"><span className={'tile-icon '+['lime','cyan','peach','blue'][i%4]}><Icon size={22}/></span><ArrowUpRight size={19}/></div><h2>{s.name}</h2><small>{s.facility}</small><p>{s.description}</p></a>})}</div>
    {!visible.length&&<p role="status">No sports match this search.</p>}</>
}

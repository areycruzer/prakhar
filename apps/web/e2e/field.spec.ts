import { expect, test, type Page } from '@playwright/test'

test.use({ viewport: {width:360,height:800}, isMobile:true, hasTouch:true })

// Input names and expected values are independent of the application's sport configuration.
const ledgers: Record<string, [Record<string,string>,string,string,string]> = {
  basketball: [{Lineup:'Blue'},'First control','Defence','0/1'],
  hockey: [{'Possession ID':'P1',Receiver:'A'},'Reception','Lost','0/1'],
  swimming: [{'Rest before (s)':'4','Length time (s)':'20'},'Length time (s)','21.51','21.51 s'],
  volleyball: [{Server:'B','Receiving group':'QA'},'Setting area','Missed','0/1'],
  gymnastics: [{'Attempt ID':'A1','Previous element':'A','Next element':'B','Start time (s)':'1','End time (s)':'2'},'Coach observation','Interrupted','0/1'],
  'table-tennis': [{},'Observed return','Elsewhere','0/1'],
  kabaddi: [{Raider:'P','Our score before':'0','Their score before':'0','Our score after':'1','Their score after':'0'},'Our score after','2','1/1'],
  handball: [{'Transition group':'A','Regain time (s)':'1','End time (s)':'3'},'Ending','Turnover','0/1'],
  wrestling: [{'Bout ID':'W1','Bout time (s)':'60','Our period 1':'1','Their period 1':'0','Our period 2':'1','Their period 2':'0','Our official total':'3','Their official total':'0'},'Our official total','2','1/1'],
  boxing: [{'Round number':'1','Planned time (s)':'60','Completed time (s)':'50','Rest after (s)':'10','Interruption note':'Clock stopped'},'Completed time (s)','60','1/1'],
  judo: [{'Bout ID':'J1','Official time (s)':'90','Official score':'1','Penalties':'0','Source sheet reference':'S1'},'Review status','Verified','1/1'],
  archery: [{'Meet reference':'M1','Published score':'400','Result reference':'S1'},'Published score','405','1/1'],
}

async function edit(page: Page,name:string,value:string) {
  const input=page.locator('.sp-editor').getByLabel(name)
  if(await input.evaluate(e=>e.tagName)==='SELECT') await input.selectOption({label:value})
  else await input.fill(value)
}

async function savePair(page:Page,sport:string) {
  const tap=(name:string)=>page.getByRole('button',{name,exact:true}).tap()
  switch(sport) {
    case 'athletics':
      await page.getByLabel('400 m split (s)').fill('78')
      await page.getByLabel('800 m total (s)').fill('75')
      await expect(page.getByRole('button',{name:'Save time'})).toBeDisabled()
      await page.getByLabel('800 m total (s)').fill('160')
      await tap('Save time')
      await page.getByLabel('800 m total (s)').fill('161')
      await tap('Save time')
      return '2:41'
    case 'badminton':
      await page.getByLabel('Confirmed interval (s)').fill('1.01')
      await tap('Save return')
      await page.getByLabel('Confirmed interval (s)').fill('1.00')
      await tap('Save return')
      return '1/1'
    case 'cricket':
      await tap('Place first bounce on map')
      await tap('Confirm inside')
      await tap('Confirm outside')
      return '0/1'
    case 'football':
      await page.getByLabel('Passer').fill('A')
      await page.getByLabel('Receiver').fill('A')
      await expect(page.getByRole('button',{name:'Save possession'})).toBeDisabled()
      await page.getByLabel('Receiver').fill('B')
      await page.getByLabel('Outcome').selectOption('Controlled')
      await tap('Save possession')
      await page.getByLabel('Outcome').selectOption('Turnover')
      await tap('Save possession')
      return '0/1'
    default: {
      const [fields,change,value,expected]=ledgers[sport]
      for(const [name,v] of Object.entries(fields)) await edit(page,name,v)
      await page.locator('.sp-editor .sp-primary').tap()
      await page.locator('.sp-row summary').first().tap()
      await page.locator('.sp-row button').first().tap()
      await edit(page,change,value)
      await tap('Save correction')
      return expected
    }
  }
}

for (const sport of ['athletics','badminton','cricket','football',...Object.keys(ledgers)]) {
  test(sport+' · local log, correction, offline reload and session isolation',async({page,context})=>{
    const uncaught:string[]=[]
    page.on('pageerror',e=>uncaught.push(e.message))
    await page.goto('/#sports/'+sport)
    await expect(page.locator('.sp-kicker')).toHaveText('Synthetic example')
    await page.evaluate(async()=>{await navigator.serviceWorker.ready})
    await page.waitForFunction(()=>!!navigator.serviceWorker.controller)
    await context.setOffline(true)
    await page.getByRole('button',{name:'+ New session'}).tap()
    await page.getByLabel('Session name').fill('QA · '+sport)
    await page.getByRole('button',{name:'Create empty log'}).tap()
    await expect(page.locator('.sp-kicker')).toHaveText('Manual record')
    const expected=await savePair(page,sport)
    await expect(page.locator('.sp-log [role=status]')).toHaveText('Saved on this device')
    await page.reload({waitUntil:'domcontentloaded'})
    await expect(page.locator('.sp-metrics dd').first()).toHaveText(expected)
    await page.locator('.sp-log summary').tap()
    await expect(page.locator('.sp-entry')).toHaveCount(2)
    const sessions=page.getByLabel('Choose saved session')
    await sessions.selectOption('example')
    await expect(page.locator('.sp-log summary')).toContainText('0 changes')
    await sessions.selectOption({label:'QA · '+sport})
    await expect(page.locator('.sp-log summary')).toContainText('2 changes')
    expect(uncaught).toEqual([])
    await context.setOffline(false)
  })
}

test('TCX rejects invalid inputs, previews two laps and stores only the reviewed timing result',async({page})=>{
  await page.goto('/#sports/athletics')
  await page.getByText('Import TCX timing file').tap()
  const picker=page.locator('input[type=file]')
  const load=(xml:string)=>picker.setInputFiles({name:'trial.tcx',mimeType:'application/xml',buffer:Buffer.from(xml)})
  const lap=(s:number,m=400)=>'<Lap><TotalTimeSeconds>'+s+'</TotalTimeSeconds><DistanceMeters>'+m+'</DistanceMeters></Lap>'
  const xml=(laps:string)=>'<TrainingCenterDatabase><Activities><Activity Sport="Running">'+laps+'<Notes>DEVICE_PRIVATE_FIXTURE</Notes></Activity></Activities></TrainingCenterDatabase>'
  for(const [text,warning] of [
    ['','non-empty'],['<unfinished>','Could not read'],['<!DOCTYPE test>','entity declarations'],
    [xml(lap(80)),'exactly two'],[xml(lap(80,390)+lap(81)),'395–405'],[xml(lap(0)+lap(82)),'positive time'],
    [xml(lap(79)+lap(84)).replace('Running','Biking'),'running activity'],
  ]) {
    await load(text)
    await expect(page.getByRole('alert')).toContainText(warning)
    await expect(page.locator('.sp-log summary')).toContainText('0 changes')
  }
  await load(xml(lap(79)+lap(84)))
  await expect(page.getByText('Total · 163.00 s')).toBeVisible()
  await expect(page.locator('.sp-log summary')).toContainText('0 changes')
  await page.getByRole('button',{name:'Import into latest run'}).tap()
  await expect(page.locator('.sp-log [role=status]')).toHaveText('Saved on this device')
  await page.reload()
  await expect(page.locator('.sp-metrics')).toContainText('2:43')
  await expect(page.locator('.sp-log summary')).toContainText('1 change')
  expect(await page.evaluate(()=>JSON.stringify(localStorage))).not.toContain('DEVICE_PRIVATE_FIXTURE')
})

test('manual assessment stations keep results and correction history offline',async({page,context})=>{
  test.setTimeout(90000)
  const stations: [string,number,Record<string,string>][]=[
    ['Standing broad jump',180,{}],['6 × 10 m shuttle',15,{legs:'6',turns:'5'}],['100 m race',15,{lane:'2'}],
    ['Medicine-ball throw',7,{mass:'2'}],['800 m race',160,{bib:'21',lap1:'79',lap2:'81'}],
    ['Squat',8,{depth:'QA1',support:'QA2',tempo:'QA3',partial:'2'}],['Single-leg balance',10,{aids:'QA',cap:'30',resets:'0'}],
    ['Push-ups',10,{depth:'QA',partial:'0'}],['10 m sprint',3,{stance:'QA',finish:'QA'}],['Vertical jump',40,{}],
    ['Cricket bowling',250,{back:'1000',front:'1250'}],['Badminton footwork',1.2,{base:'QA'}],
  ]
  await page.goto('/#fitness')
  await page.evaluate(async()=>{await navigator.serviceWorker.ready})
  await page.waitForFunction(()=>!!navigator.serviceWorker.controller)
  await context.setOffline(true)
  for(const [i,[name,result,other]] of stations.entries()){
    if(i===5) await page.getByRole('button',{name:'Training drills · 7'}).tap()
    await page.locator('.wf-stations b').getByText(name,{exact:true}).tap()
    const form=page.locator('form').filter({has:page.getByRole('button',{name:'Save attempt'})})
    const fill=(field:string,v:string)=>form.locator('input[name="'+field+'"]').fill(v)
    for(const [field,v] of Object.entries({surface:'QA floor',value:String(result),...other})) await fill(field,v)
    if(name==='800 m race'){
      await fill('lap2','82')
      await form.getByRole('button',{name:'Save attempt'}).tap()
      await expect(form.getByRole('alert')).toContainText('Reconcile both lap times')
      await fill('lap2','81')
    }
    await form.getByRole('button',{name:'Save attempt'}).tap()
    await expect(page.locator('article.wf-item').first()).toContainText(String(result))
  }
  await page.getByRole('button',{name:'Edit attempt'}).first().tap()
  await page.locator('input[name="value"]').first().fill('1.15')
  await page.locator('input[name="reason"]').fill('QA correction')
  await page.getByRole('button',{name:'Save revision'}).tap()
  await page.reload({waitUntil:'domcontentloaded'})
  await expect(page.getByText('Revision history · 2')).toBeVisible()
  await expect(page.locator('article.wf-item').first()).toContainText('QA correction')
  const rows=await page.evaluate(()=>JSON.parse(localStorage.getItem('prakhar.workflows.v1')!).attempts.filter((a:{surface:string})=>a.surface==='QA floor'))
  expect(rows).toHaveLength(13)
  expect(new Set(rows.map((a:{station:string})=>a.station)).size).toBe(12)
  await context.setOffline(false)
})

test('a failed independent check, disputed contact or moved camera withholds the synthetic distance',async({page})=>{
  await page.goto('/#calibration')
  const reading=page.locator('.pc-reading strong')
  await expect(reading).toHaveText(/^\d+\.\d cm$/)
  await page.getByRole('checkbox').uncheck()
  await expect(reading).toHaveText('—')
  await page.getByRole('checkbox').check()
  await page.getByLabel('E across from A').fill('90')
  await expect(page.locator('.pc-check')).toContainText('Distance withheld')
  await expect(reading).toHaveText('—')
  await page.getByRole('button',{name:'Restore example'}).tap()
  await expect(reading).toHaveText(/^\d+\.\d cm$/)
  await page.getByRole('button',{name:'Camera moved · clear marks'}).tap()
  await expect(page.locator('.pc-check')).toContainText('Calibration cleared')
  await expect(reading).toHaveText('—')
  await page.locator('input[type=file]').setInputFiles({name:'bad.png',mimeType:'image/png',buffer:Buffer.from('invalid')})
  await expect(page.getByRole('alert')).toContainText('could not be opened')
  await expect(reading).toHaveText('—')
})

test('Samarth distinguishes an offer, a failed replacement, use and facility repair',async({page})=>{
  await page.clock.setFixedTime(new Date('2026-12-05T09:00:00Z'))
  await page.goto('/#samarth')
  const tap=(name:string)=>page.getByRole('button',{name,exact:true}).tap()
  const offer=async(day:string)=>{
    await page.getByLabel('Replacement date').fill(day)
    await page.getByLabel('Space, route and access checks').fill('QA venue')
    await tap('Record replacement offer')
  }
  await offer('2026-12-08')
  await page.getByLabel('Confirmation or barrier').fill('QA barrier')
  await tap('Save athlete response')
  await expect(page.getByRole('alert')).toContainText('Confirm use after')
  await page.getByLabel('Athlete response').selectOption('reopen')
  await tap('Save athlete response')
  await offer('2026-12-05')
  await page.getByLabel('Confirmation or barrier').fill('QA attended')
  await tap('Save athlete response')
  await expect(page.getByText(/Replacement used ·/)).toBeVisible()
  await page.goto('/#officials')
  await tap('Access requests')
  await page.getByText('Verify facility repair').tap()
  await page.getByLabel('Verifier and evidence').fill('QA evidence')
  await tap('Record verification')
  await page.goto('/#samarth')
  await page.locator(".wf-picker select").selectOption("noor")
  await expect(page.getByText(/Facility repair · .*QA evidence/)).toBeVisible()
  await expect(page.getByText(/Participation · 8\/8/)).toContainText('8/12')
  await page.getByText(/Request history/).tap()
  await expect(page.getByText(/reopen · QA barrier/)).toBeVisible()
})

test('damaged record and write failures give explicit warnings',async({page})=>{
  await page.goto('/#sports/cricket')
  await page.evaluate(()=>localStorage.setItem('prakhar:sport:v1:cricket:example','{bad'))
  await page.reload()
  await expect(page.getByRole('alert')).toContainText('Saved data is unavailable')
  await page.getByRole('button',{name:'Confirm outside'}).tap()
  expect(await page.evaluate(()=>localStorage.getItem('prakhar:sport:v1:cricket:example'))).toBe('{bad')
  await page.evaluate(()=>localStorage.removeItem('prakhar:sport:v1:cricket:example'))
  await page.reload()
  await page.evaluate(()=>{
    Storage.prototype.setItem=()=>{throw new DOMException('QA full storage','QuotaExceededError')}
  })
  await page.getByRole('button',{name:'Confirm outside'}).tap()
  await expect(page.getByRole('alert')).toContainText('in memory only')
  await expect(page.locator('.sp-metrics')).toContainText('7/12')
  await page.reload()
  await expect(page.locator('.sp-metrics')).toContainText('8/12')
})

test('a new athlete can carry a goal, retest and verified competition into the coach timeline',async({page})=>{
  await page.goto('/#athlete')
  const tap=(name:string)=>page.getByRole('button',{name,exact:true}).tap()
  async function submit(button:string,values:Record<string,string>){
    const form=page.locator('form').filter({has:page.getByRole('button',{name:button,exact:true})})
    for(const [key,value] of Object.entries(values)) {
      const field=form.locator('[name="'+key+'"]')
      if(await field.evaluate(e=>e.tagName)==='SELECT') await field.selectOption(value)
      else await field.fill(value)
    }
    await tap(button)
  }
  await page.getByText('Add athlete',{exact:true}).tap()
  await submit('Create profile',{name:'QA player',sport:'Badminton',age:'U17',metric:'QA returns',unit:'hits',max:'10',protocol:'QA court'})
  await submit('Save observation',{value:'6',note:'QA baseline'})
  await tap('Goals & retests')
  await submit('Set goal',{target:'8',cue:'QA training'})
  await submit('Save retest',{value:'9',note:'QA retest'})
  await page.getByText('Review outcome · Goal met').tap()
  await submit('Save decision',{decision:'close',note:'QA closed'})
  await tap('Competition')
  await submit('Save competition',{event:'QA meet',level:'Local',round:'Final',source:'Sheet 1',result:'9',unit:'hits',place:'4',field:'3',conditions:'QA fixture'})
  await expect(page.getByRole('alert')).toContainText('Place exceeds field size')
  await submit('Save competition',{place:'2'})
  await tap('Confirm source checked')
  await page.goto('/#coach')
  await page.reload()
  await tap('Time Machine')
  const timeline=page.locator('article.wf-item')
  await expect(timeline).toHaveCount(3)
  for(const content of ['QA baseline','QA retest','QA meet']) await expect(timeline.filter({hasText:content})).toHaveCount(1)
})

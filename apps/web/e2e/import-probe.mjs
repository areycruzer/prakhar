// Explicit opt-in probe, run against a local production preview with docs/qa/CLIP-TESTS.md.
import {chromium} from '@playwright/test'
import {resolve} from 'node:path'
import {strict as assert} from 'node:assert'
const folder = process.argv[2]
const suite = process.argv[3] || 'motion'
assert(['motion','formats','invalid'].includes(suite), 'Use motion, formats or invalid')
assert(folder, 'Provide the local fixture directory')
const base = new URL(process.env.PRAKHAR_BASE || 'http://127.0.0.1:4287/')
assert(['localhost','127.0.0.1'].includes(base.hostname))
const browser = await chromium.launch({executablePath:process.env.PRAKHAR_CHROME})
const context = await browser.newContext({viewport:{width:390,height:844}, hasTouch:true, isMobile:true})
const page = await context.newPage()
page.setDefaultTimeout(7000)
const suspect = [], errors = []
context.on('request',r=>{
  const u = new URL(r.url())
  if(['http:','https:'].includes(u.protocol) && (u.origin!==base.origin || r.method()!=='GET' || r.postDataBuffer())) suspect.push([r.method(),u.pathname])
})
page.on('pageerror', e=>errors.push(e.message))
const button = name => page.getByRole('button',{name,exact:true})
const status = () => page.locator('.studio-info [role=status]').innerText()
const upload = file=>page.locator('.studio input[type=file]').setInputFiles(resolve(folder,file))
const measure = ()=>page.evaluate(()=>{
  const v=document.querySelector('.studio video')
  const box=v?.getBoundingClientRect()
  return {source:[v?.videoWidth,v?.videoHeight],display:box?[box.width,box.height]:null,
    duration:v?.duration, mediaError:v?.error?.code, videoTime:v?.currentTime, ended:v?.ended,
    playButton:document.querySelector('.transport button')?.getAttribute('aria-label'),
    angle:document.querySelector('.studio-metrics b')?.textContent,
    observed:document.querySelector('.studio-metrics div:last-child b')?.textContent,
    reps:document.querySelector('.studio-control small')?.textContent,
    notice:document.querySelector('.studio-info [role=status]')?.textContent,scrollWidth:document.documentElement.scrollWidth}
})
const records = ()=>page.evaluate(async()=>{
  const db = await new Promise((ok,no)=>{
    const r=indexedDB.open('prakhar-studio');r.onsuccess=()=>ok(r.result);r.onerror=()=>no(r.error)
  })
  const list = await new Promise((ok,no)=>{
    const r=db.transaction('sessions').objectStore('sessions').getAll();r.onsuccess=()=>ok(r.result);r.onerror=()=>no(r.error)
  })
  db.close()
  return list.map(({label,samples,...rest})=>({
    label, fields:Object.keys(rest), count:samples.length,
    pose:samples.filter(s=>s.points.length===33).length,world:samples.filter(s=>s.world?.length===33).length,
    monotone:samples.every((s,i)=>i===0||s.time>samples[i-1].time),
    start:samples[0]?.time, end:samples.at(-1)?.time
  }))
})
const log = (name,data)=>console.log(JSON.stringify({name,...data}))
const play = async(file,engine)=>{
  await upload(file)
  await page.waitForFunction(()=>document.querySelector('.studio video')?.readyState>=2)
  if(file==='pose_squats.mp4'){
    await page.getByLabel('Single-person squat drill').check()
    await button('Save pose track').click()
    log('empty-before-analysis',{notice:await status()})
  }
  await page.getByLabel('Pose model').selectOption(engine)
  await button('Enable local pose').click()
  await page.waitForFunction(()=>/Could not load|Local pose active/.test(document.querySelector('.studio-info [role=status]')?.textContent || ''),null,{timeout:20000})
  if((await status()).startsWith('Could not load') && file==='pose_1.mp4'){
    log('cold-lite-offline',{notice:await status()})
    await context.setOffline(false)
    await button('Enable local pose').click()
    await button('Pause pose').waitFor({timeout:20000})
    await context.setOffline(true)
  }
  await button('Pause pose').waitFor({timeout:20000})
  const speed=1
  await page.locator('.studio video').evaluate((v,s)=>v.playbackRate=s,speed)
  await button('Play').click()
  await page.waitForFunction(()=>document.querySelector('.studio video')?.ended,null,{timeout:30000})
  await page.waitForTimeout(250)
  const result=await measure()
  await button('Save pose track').click()
  await page.waitForTimeout(250)
  const record=(await records()).find(r=>r.label===file)
  log(file,{engine,speed,...result,save:await status(),record})
  assert.equal(result.playButton,'Play')
  const [w,h]=result.source, [x,y]=result.display
  assert(Math.abs(w/h/(x/y)-1)<.005)
  if(file==='blank.mp4'){
    assert(!record)
    assert.match(await status(), /No visible pose/)
  }else{
    assert(record && record.pose>0 && record.monotone,'Expect a saved positive track in source order')
    assert(record.world>0)
    if(file==='pose_squats.mp4'){
      assert(record.count<=65)
      assert.match(result.reps,/· 2\./)
    }else assert(!result.reps)
  }
}
try{
  log('environment',{chrome:browser.version()})
  await page.goto(new URL('#studio',base).href)
  await page.evaluate(async()=>{await navigator.serviceWorker.ready})
  await page.waitForFunction(()=>!!navigator.serviceWorker.controller)
  const target=suite==='motion'?'pose_squats.mp4':'sports2d.mp4'
  if(suite==='invalid'){
    for(const file of ['corrupt.mp4','empty.mp4','audio.mp4','rotated.mp4']){
      await upload(file)
      await page.waitForTimeout(500)
      const evidence=await measure()
      log(file,evidence)
      if(file==='rotated.mp4')assert.deepEqual(evidence.source,[1280,720])
      else{
        assert.match(evidence.notice,file==='audio.mp4'?/no video track/:/unreadable/)
        assert(await button('Enable local pose').isDisabled())
      }
    }
    await play('blank.mp4','full')
    assert.deepEqual(await records(),[])
    log('rejected-inputs',{suspect,errors})
    assert.deepEqual(suspect,[])
    assert.deepEqual(errors,[])
  }else if(suite==='motion'){
    await play('pose_squats.mp4','full')
    await page.getByLabel('Playback time').fill('1.37')
    await page.waitForTimeout(350)
    await button('Inspect decoded frame').click()
    await page.waitForTimeout(500)
    assert.match((await page.locator('.studio-control small').allTextContents()).join(' '),/1\.200 s/)
    log('seek-backwards',{...await measure(),decoded:await page.locator('.studio-control small').allTextContents()})
    await page.setViewportSize({width:1440,height:900})
    log('portrait-on-desktop',await measure())
    await page.setViewportSize({width:390,height:844})
    await button('Use track as reference').click()
    await context.setOffline(true)
    await play('pose_1.mp4','lite')
    assert.match(await page.locator('.studio-clock').innerText(),/same aspect ratio/)
    log('ghost',{readout:await page.locator('.studio-clock').innerText()})
    await button('3D').click()
    await page.waitForTimeout(500)
    log('twin',{canvases:await page.locator('.studio .twin-surface canvas').count(),errors})
    await button('2D').click()
  }else{
    await play('sports2d.mp4','full')
    await play('body.webm','lite')
    await context.setOffline(true)
    await play('vfr.mp4','lite')
  }
  if(suite!=='invalid'){
    await page.reload({waitUntil:'domcontentloaded'})
    const saved=page.locator('.studio-saved > div button:first-child').filter({hasText:target})
    await saved.click()
    await button('Play').click()
    await page.waitForTimeout(500)
    log('offline-replay',{cursor:await page.locator('.transport code').innerText(),...await measure(),records:(await records()).length})
    assert((await measure()).observed>0)
    assert(parseFloat(await page.locator('.transport code').innerText())>0)
    await button('Delete '+target).click()
    await saved.waitFor({state:'detached'})
    await page.reload({waitUntil:'domcontentloaded'})
    await page.locator('.studio').waitFor()
    log('after-deletion',{records:(await records()).map(r=>r.label),suspect,errors})
    assert(!(await records()).some(r=>r.label===target))
    assert.deepEqual(suspect,[])
    assert.deepEqual(errors,[])
  }
}finally{await browser.close()}

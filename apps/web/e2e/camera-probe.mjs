// Simulates getUserMedia. This deliberately never touches a physical camera.
import {chromium} from '@playwright/test'
import {strict as assert} from 'node:assert'
import {resolve} from 'node:path'
import {accessSync} from 'node:fs'
const fixture = resolve(process.argv[2], 'fake.y4m')
accessSync(fixture)
const url = new URL(process.env.PRAKHAR_BASE || 'http://127.0.0.1:4287/')
assert(['localhost','127.0.0.1'].includes(url.hostname))
const browser = await chromium.launch({executablePath:process.env.PRAKHAR_CHROME,args:[
  '--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream','--use-file-for-fake-video-capture='+fixture,
]})
try {
  const page = await browser.newPage({viewport:{width:390,height:844}, isMobile:true, hasTouch:true})
  page.setDefaultTimeout(15000)
  const buttons = name=>page.getByRole('button',{name,exact:true})
  const errors=[],suspect=[]
  page.on('pageerror',e=>errors.push(e.message))
  page.on('request',req=>{
    const u = new URL(req.url())
    if(['http:','https:'].includes(u.protocol) && (u.origin!==url.origin || req.method()!=='GET' || req.postDataBuffer())) suspect.push([req.method(),u.pathname])
  })
  const log = async name=>console.log(JSON.stringify({name,...await page.evaluate(()=>{
    const v=document.querySelector('.studio video')
    return {source:document.querySelector('.studio-view-head span').textContent.trim(),
      size:[v?.videoWidth,v?.videoHeight],time:v?.currentTime,duration:String(v?.duration),
      max:document.querySelector('.transport input').max, button:document.querySelector('.transport button').getAttribute('aria-label'),
      angle:document.querySelector('.studio-metrics b').textContent, samples:document.querySelector('.studio-metrics div:last-child b').textContent,
      status:document.querySelector('.studio-info [role=status]').innerText, camera:window.qaTrack?.readyState}
  }),suspect,errors}))
  await page.goto(new URL('#studio',url).href)
  await buttons('Live camera').tap()
  await page.waitForFunction(()=>document.querySelector('.studio video')?.readyState>=2)
  await page.evaluate(()=>{window.qaTrack=document.querySelector('.studio video').srcObject.getVideoTracks()[0]})
  await log('preview')
  await buttons('Enable local pose').tap()
  await buttons('Pause pose').waitFor()
  await buttons('Record locally').tap()
  await page.waitForTimeout(4100)
  await log('recording')
  await buttons('Stop recording').tap()
  await page.waitForFunction(()=>document.querySelector('.studio video')?.src.startsWith('blob:')&&document.querySelector('.studio video').readyState>=2)
  await log('stopped')
  await buttons('Save pose track').tap()
  await page.waitForFunction(()=>document.querySelector('.studio-info [role=status]')?.innerText.includes('Pose track saved'))
  await log('save-immediately')
  assert(await page.evaluate(()=>window.qaTrack.readyState==='ended'))
  assert(Number(await page.locator('.studio-metrics div:last-child b').innerText())>0)
  await buttons('Enable local pose').tap()
  await buttons('Play').tap()
  await page.waitForFunction(()=>document.querySelector('.studio video')?.ended)
  await log('reanalysed')
  await buttons('Save pose track').tap()
  await page.waitForTimeout(300)
  await log('second-save')
  await buttons('Close source').tap()
  await log('closed')
  assert.deepEqual(errors,[])
  assert.deepEqual(suspect,[])
} finally {await browser.close()}

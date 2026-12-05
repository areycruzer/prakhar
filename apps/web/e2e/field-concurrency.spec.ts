import { expect, test, type Page } from '@playwright/test'

async function openPair(a:Page,b:Page,sport:string) {
  await Promise.all([a,b].map(async page=>{
    await page.goto('/#sports/'+sport)
    await expect(page.locator('.sp-log summary')).toContainText('0 changes')
  }))
}
const click=(p:Page,name:string)=>p.getByRole('button',{name,exact:true}).click()
const saved=(p:Page)=>expect(p.locator('.sp-log [role=status]')).toHaveText('Saved on this device')

test('independent delivery decisions survive a simultaneous write from two tabs',async({page,context})=>{
  const other=await context.newPage()
  await openPair(page,other,'cricket')
  await click(other,'Delivery 1 · In')
  await Promise.all([click(page,'Confirm outside'),click(other,'Confirm outside')])
  await Promise.all([saved(page),saved(other)])
  await page.reload()
  await expect(page.locator('.sp-metrics dd').first()).toHaveText('6/12')
  await page.locator('.sp-log summary').click()
  await expect(page.locator('.sp-entry')).toHaveCount(2)
  for(const n of [1,8]) await expect(page.locator('.sp-log')).toContainText('Delivery '+n+' · Inside')
})

test('a competing decision on one delivery keeps the original and warns before discarding',async({page,context})=>{
  const other=await context.newPage()
  await openPair(page,other,'cricket')
  await click(page,'Confirm outside')
  await saved(page)
  await click(other,'Mark unresolved')
  await expect(other.getByRole('alert')).toContainText('changed elsewhere')
  await expect(other.locator('.sp-log [role=status]')).toBeEmpty()
  await expect(other.locator('.sp-metrics dd').first()).toHaveText('7/11')
  await click(other,'Discard local edits and load saved version')
  await expect(other.locator('.sp-metrics dd').first()).toHaveText('7/12')
  await expect(other.locator('.sp-log summary')).toContainText('1 change')
})

test('a conflicting non-cricket save cannot silently replace the saved timing log',async({page,context})=>{
  const other=await context.newPage()
  await openPair(page,other,'athletics')
  await page.getByLabel('800 m total (s)').fill('161')
  await click(page,'Save time')
  await saved(page)
  await other.getByLabel('800 m total (s)').fill('162')
  await click(other,'Save time')
  await expect(other.getByRole('alert')).toContainText('changed elsewhere')
  await page.reload()
  await expect(page.getByLabel('800 m total (s)')).toHaveValue('161')
})

test('new logs created concurrently stay listed',async({page,context})=>{
  const other=await context.newPage()
  await openPair(page,other,'football')
  await Promise.all([page,other].map(async(p,i)=>{
    await click(p,'+ New session')
    await p.getByLabel('Session name').fill('QA '+i)
    await click(p,'Create empty log')
    await expect(p.locator('.sp-kicker')).toHaveText('Manual record')
  }))
  await page.reload()
  const options=page.getByLabel('Choose saved session').locator('option')
  await expect(options).toHaveCount(3)
  expect((await options.allTextContents()).sort()).toEqual(['Example session','QA 0','QA 1'])
})

test('reviewed feedback is bound to its own language, provider and revision',async({page})=>{
  let revision=1
  await page.route('http://127.0.0.1:8000/**',async route=>{
    const request=route.request()
    const path=new URL(request.url()).pathname
    const json=path==='/v1/coach-text'?{text:request.postDataJSON().language==='hi'?'हिंदी उत्तर':'English reply'}:
      path==='/v1/timeline/demo-kabir'?{items:[{record_id:'kabir-accuracy',revision}]}:
      path==='/v1/sync'?{results:[]}:{items:[]}
    await route.fulfill({json})
  })
  await page.goto('/#sync')
  await click(page,'Initialize 20-person example')
  await click(page,'Generate feedback')
  const feedback=page.locator('.sync-panel p[lang]')
  await expect(feedback).toHaveText('English reply')
  await click(page,'Switch language')
  await expect(feedback).toHaveCount(0)
  await click(page,'Generate feedback')
  await expect(feedback).toHaveText('हिंदी उत्तर')
  await expect(feedback).toHaveAttribute('lang','hi')
  await page.getByLabel('Provider').selectOption('local')
  await expect(feedback).toHaveCount(0)
  await page.getByLabel('Provider').selectOption('template')
  await expect(feedback).toHaveText('हिंदी उत्तर')
  revision=2
  await click(page,'Initialize 20-person example')
  await expect(page.getByText('Revision 2 · Hindi.')).toBeVisible()
  await expect(feedback).toHaveCount(0)
})

test('an interrupted write warns while another tab holds the lock, then acknowledges the save',async({page,context})=>{
  const blocker=await context.newPage()
  await openPair(page,blocker,'cricket')
  await blocker.evaluate(async()=>{
    await new Promise<void>(ready=>{
      void navigator.locks.request('prakhar:sport:v1:cricket:example',()=>{
        ready()
        return new Promise<void>(resolve=>window.addEventListener('test-release',()=>resolve(),{once:true}))
      })
    })
  })
  await click(page,'Confirm outside')
  await expect(page.locator('.sp-log [role=status]')).toHaveText('Saving…')
  const guarded=()=>page.evaluate(()=>!window.dispatchEvent(new Event('beforeunload',{cancelable:true})))
  expect(await guarded()).toBe(true)
  await blocker.evaluate(()=>window.dispatchEvent(new Event('test-release')))
  await saved(page)
  expect(await guarded()).toBe(false)
  await page.reload()
  await expect(page.locator('.sp-metrics dd').first()).toHaveText('7/12')
})

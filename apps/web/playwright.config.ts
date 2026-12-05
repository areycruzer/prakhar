import { defineConfig } from '@playwright/test'

const port=4190
const appUrl='http://127.0.0.1:'+port
export default defineConfig({
  testDir:'./e2e',
  use:{baseURL:appUrl, browserName:'chromium',
    launchOptions:process.env.PRAKHAR_CHROME?{executablePath:process.env.PRAKHAR_CHROME}:{}},
  webServer:{command:'pnpm exec vite preview --host 127.0.0.1 --port '+port+' --strictPort',url:appUrl,reuseExistingServer:!process.env.CI},
})

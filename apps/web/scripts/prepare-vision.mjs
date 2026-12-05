import { mkdir, copyFile, readdir, readFile, rename, writeFile } from 'node:fs/promises'
import { createHash } from 'node:crypto'

const models = {
  full: '5134a3aad27a58b93da0088d431f366da362b44e3ccfbe3462b3827a839011b1',
  lite: "59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a",
}
const root = new URL('../public/vision/', import.meta.url)
const assets = new URL('../node_modules/@mediapipe/tasks-vision/wasm/', import.meta.url)
await mkdir(root, { recursive: true })
for (const filename of await readdir(assets)) await copyFile(new URL(filename, assets), new URL(filename, root))

const manifest = await Promise.all(Object.keys(models).map(async variant => {
  const file = new URL(`pose_landmarker_${variant}.task`, root)
  const source = `https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_${variant}/float16/1/pose_landmarker_${variant}.task`
  let buffer
  try { buffer = await readFile(file) } catch {
    const response = await fetch(source, { signal: AbortSignal.timeout(45_000) })
    if (!response.ok) throw Error(`MediaPipe ${variant}: ${response.status}`)
    buffer = Buffer.from(await response.arrayBuffer())
    const pending = new URL(file.href+'.tmp')
    if (createHash('sha256').update(buffer).digest('hex') !== models[variant]) throw Error('Model download failed digest verification')
    await writeFile(pending, buffer)
    await rename(pending, file)
  }
  const sha256 = createHash('sha256').update(buffer).digest('hex')
  if (models[variant] && sha256 !== models[variant]) throw Error(`Unexpected ${variant} model hash: ${sha256}`)
  return { variant, source, sha256, bytes: buffer.byteLength }
}))
await writeFile(new URL('manifest.json', root), JSON.stringify(manifest,null,2))
console.log(manifest)

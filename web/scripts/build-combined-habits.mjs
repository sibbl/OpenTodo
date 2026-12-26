// Local combined APK only. Share the web projection, with no UI or translation catalog.
import { rolldown } from 'rolldown'
import { fileURLToPath } from 'node:url'

const bundle = await rolldown({
  cwd: fileURLToPath(new URL('../', import.meta.url)),
  input: 'scripts/combined-habits.mjs',
  treeshake: { moduleSideEffects: false },
  plugins: [{
    name: 'habit-parser-messages',
    resolveId(id, importer) {
      if (id === './i18n' && /\/(habits|recurrence)\.ts$/.test(importer)) return 'parser-message'
    },
    load(id) {
      if (id === 'parser-message') return 'export const t = message => message'
    },
  }],
})
await bundle.write({ file: process.argv[2], format: 'iife', minify: true })
await bundle.close()

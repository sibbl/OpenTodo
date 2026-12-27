// Local combined APK only. Share the web projection, with no UI or translation catalog.
import { basename, dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { build } from 'vite'

const output = resolve(process.argv[2])
await build({
  configFile: false,
  envDir: false,
  publicDir: false,
  root: fileURLToPath(new URL('../', import.meta.url)),
  build: {
    outDir: dirname(output),
    emptyOutDir: false,
    lib: {
      entry: 'scripts/combined-habits.mjs',
      name: 'OpenTodoCombinedHabits',
      formats: ['iife'],
      fileName: () => basename(output),
    },
    rolldownOptions: { treeshake: { moduleSideEffects: false } },
  },
  plugins: [{
    name: 'habit-parser-messages',
    enforce: 'pre',
    resolveId(id, importer) {
      if (id === './i18n' && /\/(habits|recurrence)\.ts$/.test(importer)) return 'parser-message'
    },
    load(id) {
      if (id === 'parser-message') return 'export const t = message => message'
    },
  }],
})

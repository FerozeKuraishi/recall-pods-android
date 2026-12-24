// Print one short assignment for a local coding model. No writes or model calls.
const fs = require('node:fs')
const path = require('node:path')

const root = path.resolve(__dirname, '..')
const plan = fs.readFileSync(path.join(root, 'specs/history/UX_PLAN.md'), 'utf8').replace(/\r\n/g, '\n')
const shared = plan.split('## Shared assignment\n')[1]?.split('\n## Tickets\n')[0]
const cards = plan.split('\n## Tickets\n')[1]?.split('\n## Local verification\n')[0]
if (!shared || !cards) throw new Error('Expected Shared assignment and Tickets in UX_PLAN.md')
const tasks = new Map()
for (const card of cards.trim().split(/\n(?=### UX\d+ )/)) {
  const id = card.match(/^### (UX\d+) /)?.[1]
  if (!id || tasks.has(id)) throw new Error('Missing or duplicate ticket ID in UX_PLAN.md')
  tasks.set(id, card.trim())
}

const id = process.argv[2]?.toUpperCase()
if (!id || id === '--LIST') {
  for (const task of tasks.values()) console.log(task.split('\n')[0].slice(4))
  console.log('\nPrint a prompt with node scripts/ux-task.cjs UX01')
} else if (!tasks.has(id) || process.argv.length > 3) {
  console.error('Expected one ticket ID. Run node scripts/ux-task.cjs to list them.')
  process.exitCode = 1
} else {
  const src = path.join(root, 'app/src/main/java/app/recall/pods')
  const missing = ['Components', 'Theme', 'MemorySaverScreen', 'AiModelsDialog']
    .filter(name => !fs.existsSync(path.join(src, 'ui', name + '.kt')))
  if (missing.length) {
    console.log('Baseline differs from the five-tab review. Missing UI files: ' + missing.join(', '))
    console.log('Verify scope against this checkout. UX01 also applies to the original mini-player.\n')
  }
  console.log(shared.trim() + '\n\n' + tasks.get(id))
}

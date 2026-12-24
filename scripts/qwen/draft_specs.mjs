#!/usr/bin/env node
/**
 * Drafts the OKF specs with a local model through Ollama. Every draft needs a review against the code.
 *
 *   OKF_TEMPLATES=<okf-specs checkout>/templates node scripts/qwen/draft_specs.mjs [name ...]
 *
 * Each prompt holds one template, the evidence map and the source files that matter for that document,
 * so the model describes code it was shown. Nothing leaves this computer.
 */
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const templates = process.env.OKF_TEMPLATES
if (!templates) throw new Error('Set OKF_TEMPLATES to the templates folder of an okf-specs checkout')
const model = process.env.QWEN_MODEL ?? 'qwen4:35b-a3b'
const src = 'app/src/main/java/app/recall/pods/'
const kt = names => names.split(' ').map(n => src + n + '.kt')

const adr = (slug, title, files) => [
  `decisions/${slug}`,
  { template: '02-architecture/decision-record', files, task: `Write the decision record "${title}".` },
]

const docs = Object.fromEntries([
  ['product-spec', { template: '01-product/product-spec', files: ['README.md', 'docs/legal/privacy-policy.md', ...kt('policy/Retention')],
    task: 'Cover POD-REQ-01 to POD-REQ-11 with testable acceptance criteria. There is no usage telemetry, so KPIs must be checkable without it.' }],
  ['solution-design', { template: '02-architecture/solution-design', files: ['app/build.gradle.kts', ...kt('ai/LlmBackend ai/AiRuntime data/Sync play/PlaybackFiles work/RefreshWorker RecallApp')],
    task: 'Draw C1, C2 and C3 for this single-module Android app. Packages: ai data diag feed model play policy ui work.' }],
  ['interface-contract', { template: '02-architecture/interface-contract', files: kt('ai/LlmBackend ai/LocalHttpBackend ai/ServerPolicy ai/AiReport feed/Net'),
    task: 'The app exposes no API. Describe the internal LlmBackend contract and every outbound HTTP call.' }],
  ['data-schema', { template: '02-architecture/data-schema', files: kt('data/Store model/Models'), task: 'Describe SQLite schema version 4: every table, column, index and migration.' }],
  ['module-context', { template: '03-build-test-live/module-context', files: ['app/build.gradle.kts', ...kt('RecallApp work/CleanupWorker play/PlaybackFiles')], task: 'Write the context card a coding agent reads first.' }],
  ['build-plan', { template: '03-build-test-live/build-plan', files: ['specs/history/RELEASE_PLAN.md'],
    task: 'Work units: POD-WU-01 prototype, 02 redesign, 03 release fixes R1-R5, 04 follow-ups, 05 L1+N1, 06 N2+N3, 07 L4+N4, 08 L2+L3, 09 G1+G2, 10 G4 for 350M, 11 G3, 12 G5, 13 D1, 14 V1. Units 11 to 14 are pending.' }],
  ['test-spec', { template: '03-build-test-live/test-spec', files: ['app/src/test/java/app/recall/pods/ServerPolicyTest.kt', 'app/src/test/java/app/recall/pods/CrashGuardTest.kt'],
    task: 'One test case group per requirement, using only test classes named in the evidence map. List manual checks and gaps separately.' }],
  ['tech-debt', { template: '02-architecture/tech-debt', files: kt('ai/Transcripts data/Sync play/PlaybackFiles'),
    task: 'Debts: ai/data and data/play import each other; AppViewModel (896 lines) and Screens (1062 lines) are large; no UI tests; cleartext HTTP allowed app-wide for feeds; keyword-only search; one Gradle module.' }],
  ['live-ops', { template: '03-build-test-live/live-ops', files: ['store-listing/PLAY_CONSOLE_GUIDE.md', ...kt('diag/ErrorText')],
    task: 'The app has no servers, metrics or PromQL. Cover release steps, user-sent diagnostics, runbooks and what cannot be observed.' }],
  adr('adr-001-swappable-llm-backends', 'One LlmBackend interface, three runtimes', kt('ai/LlmBackend ai/AiRuntime')),
  adr('adr-002-crash-guard', 'A saved sentinel detects native crashes while a model starts', kt('ai/CrashGuard ai/LiteRtLmBackend')),
  adr('adr-003-bm25-search', 'BM25 keyword search over pages of chunks, no embeddings', kt('ai/Transcripts ai/Features')),
  adr('adr-004-ids-never-reused', 'Show and episode ids are never reused', kt('data/Store')),
  adr('adr-005-download-gate', 'One network decision, rechecked during each transfer', kt('policy/DownloadPolicy policy/DownloadGate')),
  adr('adr-006-verified-models', 'Models are pinned to a revision and checked with SHA-256', kt('ai/ModelCatalog feed/Net')),
  adr('adr-007-pinned-ai-jobs', 'Each AI job stays on one backend; keys are tied to an origin', kt('ai/AiRuntime ai/ServerPolicy')),
  adr('adr-008-event-code-logs', 'Logs hold event codes, never free text', kt('diag/AppLogs')),
])

const system = `You write engineering specs in OKF v0.2 Markdown for an existing Android app, Recall Pods (module code POD).
Rules:
- State only what the evidence map or source files show. If something is not shown, write "Not recorded".
- Never invent numbers, dates, people, options or test results. The app is NOT in production.
- Follow the template's headings and frontmatter. Replace every placeholder. Use generated.by "agent/qwen4-35b-a3b" and generated.at "2026-12-24T18:00:00Z".
- Requirement and decision ids are fixed by the evidence map. Mermaid must be valid and match the code.
- Plain, short sentences. Answer with the Markdown file only.`

const read = p => fs.readFileSync(p, 'utf8').replace(/\r\n/g, '\n')
const wanted = process.argv.slice(2)
const names = wanted.length ? wanted : Object.keys(docs)

for (const name of names) {
  const doc = docs[name]
  if (!doc) throw new Error(`Unknown document ${name}. Choose from: ${Object.keys(docs).join(', ')}`)
  const parts = [doc.task,
    '--- TEMPLATE ---\n' + read(path.join(templates, doc.template + '.okf.md')),
    '--- EVIDENCE MAP ---\n' + read(path.join(root, 'specs/evidence-map.okf.md')),
    ...doc.files.map(f => `--- FILE ${f} ---\n` + read(path.join(root, f)))]
  const started = Date.now()
  const res = await fetch('http://127.0.0.1:11434/api/chat', {
    method: 'POST',
    body: JSON.stringify({
      model, stream: false, think: false, keep_alive: '30m',
      options: { num_ctx: 40960, num_predict: 8000, temperature: 0.2 },
      messages: [{ role: 'system', content: system }, { role: 'user', content: parts.join('\n\n') }],
    }),
  })
  if (!res.ok) throw new Error(`Ollama HTTP ${res.status}`)
  const out = await res.json()
  const text = out.message.content.trim().replace(/^```(?:markdown|md)?\n([\s\S]*)\n```$/, '$1')
  const file = path.join(root, 'specs', name + '.okf.md')
  fs.mkdirSync(path.dirname(file), { recursive: true })
  fs.writeFileSync(file, text + '\n')
  console.log(`${name}: ${Math.round((Date.now() - started) / 1000)}s, prompt ${out.prompt_eval_count}, answer ${out.eval_count}, ${out.done_reason}`)
}

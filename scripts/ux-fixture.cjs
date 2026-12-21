// Manual QA for UX_PLAN.md. Run with Node, then reverse port 18763 on a test emulator.
// Synthetic data only. No files, credentials, external services or real inference.
const http = require('node:http')

const port = 18763
const base = `http://127.0.0.1:${port}`
const seconds = 90
const rate = 8000
const pcmBytes = seconds * rate * 2
const audio = Buffer.alloc(44 + pcmBytes) // Mono, 16-bit PCM silence
audio.write('RIFF')
audio.writeUInt32LE(36 + pcmBytes, 4)
audio.write('WAVEfmt ', 8)
audio.writeUInt32LE(16, 16)
audio.writeUInt16LE(1, 20)
audio.writeUInt16LE(1, 22)
audio.writeUInt32LE(rate, 24)
audio.writeUInt32LE(rate * 2, 28)
audio.writeUInt16LE(2, 32)
audio.writeUInt16LE(16, 34)
audio.write('data', 36)
audio.writeUInt32LE(pcmBytes, 40)

const episodes = [
  ['The night the river rose and the old railway bridge became an island', 'Field notes from the river.'],
  ['Under the canopy', 'Birds nest high in the canopy.'],
  ['Quiet morning', ''],
  ['From the archive', 'A walk along the towpath.'],
]
const feed = `<?xml version="1.0"?>
<rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd"
  xmlns:podcast="https://podcastindex.org/namespace/1.0"><channel>
  <title>River Journal</title><itunes:author>Recall test feed</itunes:author>
  ${episodes.map(([title, notes], i) => `<item>
    <guid isPermaLink="false">river-${i}</guid><title>${title}</title>
    <pubDate>${new Date(Date.UTC(2026, 0, 14 - i)).toUTCString()}</pubDate>
    <description>${notes}</description><itunes:duration>${seconds}</itunes:duration>
    <enclosure url="${base}/${i}.wav" type="audio/wav" length="${audio.length}"/>
    ${i === 0 ? `<podcast:transcript url="${base}/river.vtt" type="text/vtt"/>` : ''}
  </item>`).join('\n')}
</channel></rss>`

http.createServer((req, res) => {
  function send(type, body, status = 200) {
    res.writeHead(status, { 'Content-Type': type, 'Content-Length': Buffer.byteLength(body) })
    res.end(body)
  }
  req.resume() // Discard request bodies. The test answer never depends on the prompt.
  if (req.method === 'POST' && req.url === '/v1/chat/completions') {
    res.writeHead(200, { 'Content-Type': 'text/event-stream' })
    const delta = content => res.write(`data: ${JSON.stringify({ choices: [{ delta: { content } }] })}\n\n`)
    delta('Fixture answer')
    setTimeout(() => {
      if (res.destroyed) return
      delta(' [1].')
      res.end('data: [DONE]\n\n')
    }, 1200)
  } else if (req.url === '/api/tags') {
    send('application/json', JSON.stringify({ models: [{ name: 'fixture' }] }))
  } else if (req.url === '/feed') {
    send('application/rss+xml', feed)
  } else if (req.url === '/river.vtt') {
    send('text/vtt', 'WEBVTT\n\n00:00:12.000 --> 00:00:18.000\nRainfall raised the river overnight.\n')
  } else if (/^\/[0-3]\.wav$/.test(req.url)) {
    send('audio/wav', audio)
  } else if (req.url === '/fail') {
    send('text/plain', 'Fixture unavailable', 503)
  } else {
    send('text/plain', 'Unknown fixture path', 404)
  }
}).listen(port, '127.0.0.1', () => console.log(`RSS ${base}/feed | Mock model ${base} | Ctrl+C to stop`))

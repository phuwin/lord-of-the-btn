# Multi-phone recording implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** One button on a laptop starts and stops the recording on all phones, and the laptop receives all clips.

**Architecture:** A Node server on the laptop supplies two web pages through HTTPS. The control page and the camera pages send status and commands through WebSocket connections. Each phone records with `MediaRecorder` and sends one chunk each second with an HTTP POST request.

**Tech stack:** Node 24, `ws`, `qrcode`, `node:test`, OpenSSL, HTML and JavaScript without a framework.

**Spec:** `docs/superpowers/specs/2026-12-18-multi-phone-recording-design.md`

---

## Rules for this plan

- Do not run `git commit`. The owner of the repository makes all commits. Each task ends with a checkpoint.
- The project folder is not a git repository. Do not run `git init` unless the owner tells you to.
- Run all commands from `/Users/phu.nguyen/Developer/onlyCam`.
- When a task includes a code review, also run `/thermo-code-quality-review` on the changes.
- Task 3 is a manual test on real phones. Stop after Task 3 and give the results to the owner.

## File structure

| File | Function |
|---|---|
| `package.json` | Dependencies and scripts. |
| `.gitignore` | Folders that git must ignore. |
| `server/lanAddress.js` | Finds the Wi-Fi address of the laptop. |
| `server/cert.js` | Makes the self-signed certificate with OpenSSL. |
| `server/names.js` | Makes safe folder names and file names. |
| `server/takeStore.js` | Makes take folders and adds chunks to clip files. |
| `server/hub.js` | Keeps the phone list and the take status. Contains no network code. |
| `server/app.js` | Connects HTTP routes and WebSocket connections to the hub and the store. |
| `server/index.js` | Starts the server. |
| `public/cam.html`, `public/cam.js` | Camera page. |
| `public/control.html`, `public/control.js` | Control page. |
| `public/style.css` | Styles for the two pages. |
| `spike/server.js`, `spike/index.html` | Temporary test of the chunk recording. |
| `test/*.test.js` | Automated tests. |
| `README.md` | Instructions for the operator. |

## Message protocol

All WebSocket messages are JSON text.

A camera page connects to `/ws?role=cam&id=<phoneId>`. The control page connects to `/ws?role=control`.

| Direction | Message |
|---|---|
| Camera page to server | `{ type: "status", name, facing, battery, ready, reason, recording }` |
| Camera page to server | `{ type: "ping", t0 }` |
| Server to camera page | `{ type: "pong", t0, serverTime }` |
| Server to camera page | `{ type: "welcome", take }` where `take` is the current take or `null` |
| Server to camera page | `{ type: "start", take: { id, name, startAt } }` |
| Server to camera page | `{ type: "stop" }` |
| Control page to server | `{ type: "record", name }` |
| Control page to server | `{ type: "stop" }` |
| Server to control page | `{ type: "state", camUrl, take, nextTakeName, phones }` |

HTTP routes:

| Route | Function |
|---|---|
| `GET /` | Control page. |
| `GET /cam` | Camera page. |
| `GET /qr.svg` | QR code of the camera page address. |
| `POST /chunk?take=&phone=&name=&seq=&ext=` | Adds one chunk to a clip file. |
| `POST /snapshot?phone=` | Stores the last JPEG picture of a phone. |
| `GET /snapshot?phone=` | Supplies the last JPEG picture of a phone. |

---

### Task 1: Project files

**Files:**
- Create: `package.json`
- Create: `.gitignore`

- [ ] **Step 1: Write `package.json`**

```json
{
  "name": "onlycam",
  "private": true,
  "type": "module",
  "scripts": {
    "start": "node server/index.js",
    "spike": "node spike/server.js",
    "test": "node --test"
  },
  "dependencies": {
    "qrcode": "^1.5.4",
    "ws": "^8.18.0"
  }
}
```

- [ ] **Step 2: Write `.gitignore`**

```
node_modules/
recordings/
.cert/
spike/out/
```

- [ ] **Step 3: Install the dependencies**

Run: `npm install`
Expected result: the command ends without errors and `node_modules/ws` exists.

- [ ] **Step 4: Checkpoint**

Do not commit. Continue with Task 2.

---

### Task 2: Laptop address and certificate

**Files:**
- Create: `server/lanAddress.js`
- Create: `server/cert.js`
- Test: `test/lanAddress.test.js`
- Test: `test/cert.test.js`

- [ ] **Step 1: Write the tests that fail**

`test/lanAddress.test.js`:

```js
import test from 'node:test';
import assert from 'node:assert/strict';
import { lanAddress } from '../server/lanAddress.js';

test('lanAddress returns the first external IPv4 address', () => {
  const interfaces = {
    lo0: [{ family: 'IPv4', internal: true, address: '127.0.0.1' }],
    en0: [
      { family: 'IPv6', internal: false, address: 'fe80::1' },
      { family: 'IPv4', internal: false, address: '192.168.1.20' },
    ],
  };
  assert.equal(lanAddress(interfaces), '192.168.1.20');
});

test('lanAddress returns the loopback address when no network exists', () => {
  assert.equal(lanAddress({}), '127.0.0.1');
});
```

`test/cert.test.js`:

```js
import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import { ensureCert } from '../server/cert.js';

test('ensureCert writes a certificate and uses it again', async () => {
  const dir = await fs.mkdtemp(path.join(os.tmpdir(), 'onlycam-cert-'));
  const first = ensureCert(dir, '192.168.1.20');
  assert.match(first.cert.toString(), /BEGIN CERTIFICATE/);
  assert.match(first.key.toString(), /PRIVATE KEY/);
  const second = ensureCert(dir, '192.168.1.20');
  assert.deepEqual(second.cert, first.cert);
});
```

- [ ] **Step 2: Run the tests**

Run: `node --test test/lanAddress.test.js test/cert.test.js`
Expected result: FAIL with `Cannot find module`.

- [ ] **Step 3: Write `server/lanAddress.js`**

```js
import os from 'node:os';

export function lanAddress(interfaces = os.networkInterfaces()) {
  for (const list of Object.values(interfaces)) {
    for (const item of list ?? []) {
      if (item.family === 'IPv4' && !item.internal) return item.address;
    }
  }
  return '127.0.0.1';
}
```

- [ ] **Step 4: Write `server/cert.js`**

```js
import { execFileSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';

// One certificate per address: a new Wi-Fi address gets a new certificate.
export function ensureCert(dir, host) {
  const keyPath = path.join(dir, `${host}.key.pem`);
  const certPath = path.join(dir, `${host}.cert.pem`);
  if (!fs.existsSync(keyPath) || !fs.existsSync(certPath)) {
    fs.mkdirSync(dir, { recursive: true });
    execFileSync(
      'openssl',
      [
        'req', '-x509', '-newkey', 'rsa:2048', '-nodes',
        '-keyout', keyPath,
        '-out', certPath,
        '-days', '825',
        '-subj', '/CN=onlyCam',
        '-addext', `subjectAltName=IP:${host},DNS:localhost`,
      ],
      { stdio: 'ignore' },
    );
  }
  return { key: fs.readFileSync(keyPath), cert: fs.readFileSync(certPath) };
}
```

- [ ] **Step 5: Run the tests again**

Run: `node --test test/lanAddress.test.js test/cert.test.js`
Expected result: 3 tests pass.

- [ ] **Step 6: Checkpoint**

Do not commit. Continue with Task 3.

---

### Task 3: Chunk recording test on real phones

This task answers one question. Can the server join the chunks from each phone into a valid video file?
The task also tests the WebSocket connection through the self-signed certificate.
The code in `spike/` is temporary.

**Files:**
- Create: `spike/server.js`
- Create: `spike/index.html`

- [ ] **Step 1: Write `spike/server.js`**

```js
import https from 'node:https';
import fs from 'node:fs';
import path from 'node:path';
import { WebSocketServer } from 'ws';
import { ensureCert } from '../server/cert.js';
import { lanAddress } from '../server/lanAddress.js';

const dir = import.meta.dirname;
const out = path.join(dir, 'out');
fs.mkdirSync(out, { recursive: true });
const host = lanAddress();

const server = https.createServer(ensureCert(path.join(dir, '..', '.cert'), host), (req, res) => {
  const url = new URL(req.url, 'http://local');
  if (req.method === 'POST' && url.pathname === '/chunk') {
    const id = String(url.searchParams.get('id')).replace(/[^a-z0-9-]/gi, '');
    const ext = url.searchParams.get('ext') === 'mp4' ? 'mp4' : 'webm';
    const parts = [];
    req.on('data', (part) => parts.push(part));
    req.on('end', () => {
      fs.appendFileSync(path.join(out, `${id}.${ext}`), Buffer.concat(parts));
      res.end('ok');
    });
    return;
  }
  res.writeHead(200, { 'content-type': 'text/html; charset=utf-8' });
  res.end(fs.readFileSync(path.join(dir, 'index.html')));
});

new WebSocketServer({ server, path: '/ws' }).on('connection', (ws) => ws.send('hello'));
server.listen(8443, () => console.log(`Open https://${host}:8443/ on each phone`));
```

- [ ] **Step 2: Write `spike/index.html`**

```html
<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>onlyCam spike</title>
</head>
<body>
<video id="preview" autoplay muted playsinline style="width:100%"></video>
<p>
  <select id="facing">
    <option value="environment">Back camera</option>
    <option value="user">Front camera</option>
  </select>
  <button id="toggle">Start</button>
</p>
<pre id="log"></pre>
<script>
const MIME_TYPES = ['video/mp4;codecs=avc1.42E01E,mp4a.40.2', 'video/mp4', 'video/webm;codecs=vp9,opus', 'video/webm'];
const $ = (id) => document.getElementById(id);
const log = (text) => { $('log').textContent += `${text}\n`; };
const id = `${Date.now()}`;
let stream;
let recorder;
let sent = 0;
let chain = Promise.resolve();

const ws = new WebSocket(`wss://${location.host}/ws`);
ws.onmessage = () => log('WebSocket: ok');
ws.onerror = () => log('WebSocket: FAILED');

async function openCamera() {
  stream?.getTracks().forEach((track) => track.stop());
  stream = await navigator.mediaDevices.getUserMedia({
    video: { facingMode: { ideal: $('facing').value }, width: { ideal: 1920 }, height: { ideal: 1080 }, frameRate: { ideal: 30 } },
    audio: { echoCancellation: false, noiseSuppression: false, autoGainControl: false },
  });
  $('preview').srcObject = stream;
  const settings = stream.getVideoTracks()[0].getSettings();
  log(`Camera: ${settings.width}x${settings.height} at ${settings.frameRate} fps`);
}

$('facing').onchange = () => openCamera().catch((err) => log(`Camera: FAILED ${err.name}`));

$('toggle').onclick = () => {
  if (recorder) {
    recorder.stop();
    recorder = null;
    $('toggle').textContent = 'Start';
    return;
  }
  const mimeType = MIME_TYPES.find((type) => MediaRecorder.isTypeSupported(type));
  const ext = mimeType.startsWith('video/mp4') ? 'mp4' : 'webm';
  log(`Recorder: ${mimeType}`);
  recorder = new MediaRecorder(stream, { mimeType, videoBitsPerSecond: 8_000_000 });
  recorder.ondataavailable = (event) => {
    if (event.data.size === 0) return;
    chain = chain
      .then(() => fetch(`/chunk?id=${id}&ext=${ext}`, { method: 'POST', body: event.data }))
      .then(() => { sent += 1; $('toggle').title = `${sent}`; if (sent % 10 === 0) log(`Chunks sent: ${sent}`); })
      .catch((err) => log(`Chunk: FAILED ${err.message}`));
  };
  recorder.onstop = () => chain.then(() => log(`Stopped. Chunks sent: ${sent}`));
  recorder.start(1000);
  $('toggle').textContent = 'Stop';
};

openCamera().catch((err) => log(`Camera: FAILED ${err.name}`));
</script>
</body>
</html>
```

- [ ] **Step 3: Start the spike server**

Run: `npm run spike`
Expected result: the terminal shows `Open https://<address>:8443/ on each phone`.

- [ ] **Step 4: Record with one iPhone and one Android phone**

Do these steps on each phone. The owner does this step, because it needs real phones.

1. Connect the phone to the same Wi-Fi network as the laptop.
2. Open the address from the terminal in Safari on the iPhone or in Chrome on the Android phone.
3. Accept the certificate warning.
4. Permit camera access and microphone access.
5. Read the log on the page. Write down the `Camera`, `Recorder`, and `WebSocket` lines.
6. Press Start. Record for 20 seconds. Press Stop.
7. Wait for the `Stopped` line.
8. Load the page again. Select the front camera. Record for 2 minutes. Press Stop.

- [ ] **Step 5: Examine the files**

Run:

```bash
for f in spike/out/*; do
  echo "== $f"
  ffprobe -v error -show_entries format=format_name,duration -show_entries stream=codec_name,width,height -of compact "$f"
  ffmpeg -v error -i "$f" -f null - && echo "decode ok"
done
```

Expected result for each file:

- `duration` agrees with the recording time to 2 seconds.
- The video stream shows `width=1920` and `height=1080`, or the two values in the opposite sequence.
- The file contains one video stream and one audio stream.
- The `ffmpeg` command prints no errors and the terminal shows `decode ok`.

Open each file in the video editor of the band. The picture and the sound must play from start to end.

- [ ] **Step 6: Decision**

Stop here and give these results to the owner:

- The `Camera`, `Recorder`, and `WebSocket` lines from each phone.
- The `ffprobe` output for each file.

Continue with Task 4 only if all files are valid and each phone shows `WebSocket: ok`.

If the iPhone files are not valid, do not continue. Tell the owner.
A possible alternative is that the phone keeps the full clip and sends it after the stop.

If a phone shows `WebSocket: FAILED`, do not continue. Tell the owner.
A possible alternative is Server-Sent Events for the commands.

---

### Task 4: Safe names

**Files:**
- Create: `server/names.js`
- Test: `test/names.test.js`

- [ ] **Step 1: Write the test that fails**

```js
import test from 'node:test';
import assert from 'node:assert/strict';
import { safeName, localDate } from '../server/names.js';

test('safeName keeps letters, digits, hyphens and underscores', () => {
  assert.equal(safeName('drums_1', 'phone'), 'drums_1');
  assert.equal(safeName('Trống 1', 'phone'), 'Trống-1');
});

test('safeName removes path characters', () => {
  assert.equal(safeName('../../etc/passwd', 'phone'), 'etc-passwd');
});

test('safeName uses the fallback for an empty name', () => {
  assert.equal(safeName('  ', 'phone'), 'phone');
  assert.equal(safeName(undefined, 'take-01'), 'take-01');
  assert.equal(safeName('///', 'phone'), 'phone');
});

test('safeName limits the length to 40 characters', () => {
  assert.equal(safeName('a'.repeat(60), 'phone').length, 40);
});

test('localDate uses the local calendar date', () => {
  assert.equal(localDate(new Date(2026, 11, 8, 23, 30)), '2026-12-08');
});
```

- [ ] **Step 2: Run the test**

Run: `node --test test/names.test.js`
Expected result: FAIL with `Cannot find module`.

- [ ] **Step 3: Write `server/names.js`**

```js
export function safeName(input, fallback) {
  const cleaned = String(input ?? '')
    .replace(/[^\p{L}\p{N}_-]+/gu, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 40);
  return cleaned || fallback;
}

export function localDate(date = new Date()) {
  const pad = (n) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}
```

- [ ] **Step 4: Run the test again**

Run: `node --test test/names.test.js`
Expected result: 5 tests pass.

- [ ] **Step 5: Checkpoint**

Do not commit. Continue with Task 5.

---

### Task 5: Take store

The take store makes one folder for each take and adds chunks to clip files.
Each chunk has a sequence number. The store accepts only the next number for each phone.
This rule lets a phone send a chunk again after a network failure without damage to the file.

**Files:**
- Create: `server/takeStore.js`
- Test: `test/takeStore.test.js`

- [ ] **Step 1: Write the test that fails**

```js
import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import { TakeStore } from '../server/takeStore.js';

async function makeStore() {
  const root = await fs.mkdtemp(path.join(os.tmpdir(), 'onlycam-store-'));
  return { root, store: new TakeStore(root, { today: () => '2026-12-18' }) };
}

const put = (store, take, overrides) =>
  store.appendChunk({ takeId: take.id, phoneId: 'p1', phoneName: 'drums', seq: 0, ext: 'mp4', data: Buffer.from('aaa'), ...overrides });

test('appendChunk joins chunks in sequence', async () => {
  const { root, store } = await makeStore();
  const take = await store.createTake('song');
  assert.equal(take.id, '2026-12-18/song');
  assert.deepEqual(await put(store, take, { seq: 0, data: Buffer.from('aaa') }), { ok: true });
  assert.deepEqual(await put(store, take, { seq: 1, data: Buffer.from('bbb') }), { ok: true });
  assert.deepEqual(await put(store, take, { seq: 2, data: Buffer.from('ccc') }), { ok: true });
  const file = path.join(root, '2026-12-18', 'song', 'drums.mp4');
  assert.equal(await fs.readFile(file, 'utf8'), 'aaabbbccc');
});

test('appendChunk ignores a chunk that it already has', async () => {
  const { root, store } = await makeStore();
  const take = await store.createTake('song');
  await put(store, take, { seq: 0, data: Buffer.from('aaa') });
  assert.deepEqual(await put(store, take, { seq: 0, data: Buffer.from('aaa') }), { ok: true, duplicate: true });
  const file = path.join(root, '2026-12-18', 'song', 'drums.mp4');
  assert.equal(await fs.readFile(file, 'utf8'), 'aaa');
});

test('appendChunk rejects a chunk after a gap', async () => {
  const { store } = await makeStore();
  const take = await store.createTake('song');
  await put(store, take, { seq: 0 });
  assert.deepEqual(await put(store, take, { seq: 5 }), { ok: false, error: 'gap', expected: 1 });
});

test('appendChunk rejects an unknown take', async () => {
  const { store } = await makeStore();
  assert.deepEqual(await put(store, { id: '2026-12-18/nothing' }, {}), { ok: false, error: 'unknown take' });
});

test('two phones with the same name get different files', async () => {
  const { root, store } = await makeStore();
  const take = await store.createTake('song');
  await put(store, take, { phoneId: 'p1', phoneName: 'drums' });
  await put(store, take, { phoneId: 'p2', phoneName: 'Drums' });
  const files = (await fs.readdir(path.join(root, '2026-12-18', 'song'))).sort();
  assert.deepEqual(files, ['Drums-2.mp4', 'drums.mp4']);
});

test('createTake gives automatic names and prevents a name collision', async () => {
  const { store } = await makeStore();
  assert.equal(await store.nextTakeName(), 'take-01');
  assert.equal((await store.createTake('')).name, 'take-01');
  assert.equal((await store.createTake(undefined)).name, 'take-02');
  assert.equal((await store.createTake('take-01')).name, 'take-01-2');
  assert.equal(await store.nextTakeName(), 'take-04');
});
```

- [ ] **Step 2: Run the test**

Run: `node --test test/takeStore.test.js`
Expected result: FAIL with `Cannot find module`.

- [ ] **Step 3: Write `server/takeStore.js`**

```js
import fs from 'node:fs/promises';
import path from 'node:path';
import { safeName, localDate } from './names.js';

export class TakeStore {
  constructor(rootDir, { today = () => localDate() } = {}) {
    this.rootDir = rootDir;
    this.today = today;
    this.takes = new Map();
  }

  async nextTakeName() {
    const entries = await fs.readdir(path.join(this.rootDir, this.today())).catch(() => []);
    return `take-${String(entries.length + 1).padStart(2, '0')}`;
  }

  async createTake(requestedName) {
    const date = this.today();
    const dayDir = path.join(this.rootDir, date);
    const base = safeName(requestedName, await this.nextTakeName());
    await fs.mkdir(dayDir, { recursive: true });
    let name = base;
    for (let n = 2; ; n += 1) {
      try {
        await fs.mkdir(path.join(dayDir, name));
        break;
      } catch (err) {
        if (err.code !== 'EEXIST') throw err;
        name = `${base}-${n}`;
      }
    }
    const take = { id: `${date}/${name}`, name, dir: path.join(dayDir, name), files: new Map() };
    this.takes.set(take.id, take);
    return { id: take.id, name: take.name, dir: take.dir };
  }

  async appendChunk({ takeId, phoneId, phoneName, seq, ext, data }) {
    const take = this.takes.get(takeId);
    if (!take) return { ok: false, error: 'unknown take' };
    let file = take.files.get(phoneId);
    if (!file) {
      // Compare in lower case: the macOS file system ignores letter case.
      const used = new Set([...take.files.values()].map((f) => f.base.toLowerCase()));
      const wanted = safeName(phoneName, 'phone');
      let base = wanted;
      for (let n = 2; used.has(base.toLowerCase()); n += 1) base = `${wanted}-${n}`;
      file = { base, path: path.join(take.dir, `${base}.${ext}`), nextSeq: 0 };
      take.files.set(phoneId, file);
    }
    if (seq < file.nextSeq) return { ok: true, duplicate: true };
    if (seq > file.nextSeq) return { ok: false, error: 'gap', expected: file.nextSeq };
    // Increase the number before the write, so a second request for this chunk is a duplicate.
    file.nextSeq += 1;
    try {
      await fs.appendFile(file.path, data);
    } catch (err) {
      file.nextSeq -= 1;
      throw err;
    }
    return { ok: true };
  }
}
```

- [ ] **Step 4: Run the test again**

Run: `node --test test/takeStore.test.js`
Expected result: 6 tests pass.

- [ ] **Step 5: Checkpoint**

Do not commit. Continue with Task 6.

---

### Task 6: Hub

The hub keeps the phone list and the current take.
The hub receives a `send` function for each connection, so the tests need no network.

**Files:**
- Create: `server/hub.js`
- Test: `test/hub.test.js`

- [ ] **Step 1: Write the test that fails**

```js
import test from 'node:test';
import assert from 'node:assert/strict';
import { Hub, START_DELAY_MS, OFFLINE_AFTER_MS } from '../server/hub.js';

function makeHub() {
  let clock = 1000;
  const store = {
    nextTakeName: async () => 'take-01',
    createTake: async (name) => ({ id: `2026-12-18/${name || 'take-01'}`, name: name || 'take-01' }),
  };
  const hub = new Hub({ store, now: () => clock, camUrl: 'https://laptop:8443/cam' });
  return { hub, advance: (ms) => { clock += ms; } };
}

function inbox() {
  const list = [];
  return { list, send: (msg) => list.push(msg), last: () => list.at(-1) };
}

const readyStatus = { type: 'status', name: 'drums', facing: 'front', battery: 80, ready: true, reason: '', recording: false };

test('the control page receives the phone list', async () => {
  const { hub } = makeHub();
  const control = inbox();
  const cam = inbox();
  await hub.controlConnected(control.send);
  await hub.camConnected('p1', cam.send);
  await hub.camMessage('p1', readyStatus);
  assert.deepEqual(control.last(), {
    type: 'state',
    camUrl: 'https://laptop:8443/cam',
    take: null,
    nextTakeName: 'take-01',
    phones: [{ id: 'p1', name: 'drums', facing: 'front', battery: 80, ready: true, reason: '', recording: false, connected: true }],
  });
});

test('status values from a phone are made safe', async () => {
  const { hub } = makeHub();
  const control = inbox();
  await hub.controlConnected(control.send);
  await hub.camConnected('p1', inbox().send);
  await hub.camMessage('p1', { type: 'status', name: 'x'.repeat(100), facing: 'side', battery: 'full', ready: 'yes', extra: 1 });
  const phone = control.last().phones[0];
  assert.equal(phone.name.length, 40);
  assert.equal(phone.facing, 'back');
  assert.equal(phone.battery, null);
  assert.equal(phone.ready, false);
  assert.equal('extra' in phone, false);
});

test('record does nothing when no phone is ready', async () => {
  const { hub } = makeHub();
  const cam = inbox();
  await hub.camConnected('p1', cam.send);
  await hub.record('song');
  assert.equal(hub.take, null);
  assert.equal(cam.list.some((msg) => msg.type === 'start'), false);
});

test('record sends a start time to each connected phone', async () => {
  const { hub } = makeHub();
  const control = inbox();
  const cam = inbox();
  await hub.controlConnected(control.send);
  await hub.camConnected('p1', cam.send);
  await hub.camMessage('p1', readyStatus);
  await hub.record('song');
  const take = { id: '2026-12-18/song', name: 'song', startAt: 1000 + START_DELAY_MS };
  assert.deepEqual(cam.last(), { type: 'start', take });
  assert.deepEqual(control.last().take, take);
});

test('a second record during a take does nothing', async () => {
  const { hub } = makeHub();
  const cam = inbox();
  await hub.camConnected('p1', cam.send);
  await hub.camMessage('p1', readyStatus);
  await hub.record('song');
  await hub.record('other');
  assert.equal(hub.take.name, 'song');
  assert.equal(cam.list.filter((msg) => msg.type === 'start').length, 1);
});

test('stop sends a stop message and removes the take', async () => {
  const { hub } = makeHub();
  const control = inbox();
  const cam = inbox();
  await hub.controlConnected(control.send);
  await hub.camConnected('p1', cam.send);
  await hub.camMessage('p1', readyStatus);
  await hub.record('song');
  await hub.stop();
  assert.deepEqual(cam.last(), { type: 'stop' });
  assert.equal(control.last().take, null);
});

test('a phone that connects again receives the current take', async () => {
  const { hub } = makeHub();
  const first = inbox();
  const second = inbox();
  await hub.camConnected('p1', first.send);
  await hub.camMessage('p1', readyStatus);
  await hub.record('song');
  await hub.camConnected('p1', second.send);
  assert.deepEqual(second.list[0], { type: 'welcome', take: hub.take });
});

test('the close of an old connection does not disconnect the new connection', async () => {
  const { hub } = makeHub();
  const control = inbox();
  const first = inbox();
  const second = inbox();
  await hub.controlConnected(control.send);
  await hub.camConnected('p1', first.send);
  await hub.camConnected('p1', second.send);
  await hub.camDisconnected('p1', first.send);
  assert.equal(control.last().phones[0].connected, true);
  await hub.camDisconnected('p1', second.send);
  assert.equal(control.last().phones[0].connected, false);
});

test('ping gets a pong with the server time', async () => {
  const { hub, advance } = makeHub();
  const cam = inbox();
  await hub.camConnected('p1', cam.send);
  advance(250);
  await hub.camMessage('p1', { type: 'ping', t0: 42 });
  assert.deepEqual(cam.last(), { type: 'pong', t0: 42, serverTime: 1250 });
});

test('tick marks a silent phone as not connected', async () => {
  const { hub, advance } = makeHub();
  const control = inbox();
  await hub.controlConnected(control.send);
  await hub.camConnected('p1', inbox().send);
  advance(OFFLINE_AFTER_MS + 1);
  await hub.tick();
  assert.equal(control.last().phones[0].connected, false);
  await hub.camMessage('p1', { type: 'ping', t0: 1 });
  assert.equal(control.last().phones[0].connected, true);
});
```

- [ ] **Step 2: Run the test**

Run: `node --test test/hub.test.js`
Expected result: FAIL with `Cannot find module`.

- [ ] **Step 3: Write `server/hub.js`**

```js
export const START_DELAY_MS = 500;
export const OFFLINE_AFTER_MS = 3000;

function cleanStatus(msg) {
  return {
    name: String(msg.name ?? '').slice(0, 40),
    facing: msg.facing === 'front' ? 'front' : 'back',
    battery: Number.isFinite(msg.battery) ? msg.battery : null,
    ready: msg.ready === true,
    reason: String(msg.reason ?? '').slice(0, 80),
    recording: msg.recording === true,
  };
}

export class Hub {
  constructor({ store, now = Date.now, camUrl = '' }) {
    this.store = store;
    this.now = now;
    this.camUrl = camUrl;
    this.phones = new Map();
    this.controls = new Set();
    this.take = null;
    this.starting = false;
  }

  camConnected(id, send) {
    const phone = this.phones.get(id) ?? { id, ...cleanStatus({ reason: 'starting' }) };
    Object.assign(phone, { connected: true, lastSeen: this.now(), send });
    this.phones.set(id, phone);
    // A phone that missed a stop message uses this message to stop.
    send({ type: 'welcome', take: this.take });
    return this.broadcast();
  }

  camMessage(id, msg) {
    const phone = this.phones.get(id);
    if (!phone) return undefined;
    const wasConnected = phone.connected;
    phone.connected = true;
    phone.lastSeen = this.now();
    if (msg.type === 'ping') phone.send({ type: 'pong', t0: msg.t0, serverTime: this.now() });
    if (msg.type === 'status') Object.assign(phone, cleanStatus(msg));
    if (msg.type === 'status' || !wasConnected) return this.broadcast();
    return undefined;
  }

  camDisconnected(id, send) {
    const phone = this.phones.get(id);
    if (!phone || phone.send !== send) return undefined;
    phone.connected = false;
    return this.broadcast();
  }

  // A phone that leaves the Wi-Fi range does not close its connection, so the hub measures silence.
  tick() {
    let changed = false;
    for (const phone of this.phones.values()) {
      if (phone.connected && this.now() - phone.lastSeen > OFFLINE_AFTER_MS) {
        phone.connected = false;
        changed = true;
      }
    }
    return changed ? this.broadcast() : undefined;
  }

  async controlConnected(send) {
    this.controls.add(send);
    send(await this.state());
  }

  controlDisconnected(send) {
    this.controls.delete(send);
  }

  async record(requestedName) {
    const phones = [...this.phones.values()].filter((phone) => phone.connected);
    if (this.take || this.starting || !phones.some((phone) => phone.ready)) return;
    this.starting = true;
    try {
      const { id, name } = await this.store.createTake(requestedName);
      this.take = { id, name, startAt: this.now() + START_DELAY_MS };
    } finally {
      this.starting = false;
    }
    for (const phone of phones) phone.send({ type: 'start', take: this.take });
    await this.broadcast();
  }

  stop() {
    if (!this.take) return undefined;
    this.take = null;
    // Send to all phones: a phone that the hub marked as silent can still have a connection.
    for (const phone of this.phones.values()) phone.send({ type: 'stop' });
    return this.broadcast();
  }

  async state() {
    return {
      type: 'state',
      camUrl: this.camUrl,
      take: this.take,
      nextTakeName: await this.store.nextTakeName(),
      phones: [...this.phones.values()].map(({ send, lastSeen, ...visible }) => visible),
    };
  }

  async broadcast() {
    const state = await this.state();
    for (const send of this.controls) send(state);
  }
}
```

- [ ] **Step 4: Run the test again**

Run: `node --test test/hub.test.js`
Expected result: 10 tests pass.

- [ ] **Step 5: Checkpoint**

Do not commit. Continue with Task 7.

---

### Task 7: HTTP and WebSocket server

`createApp` uses HTTPS when it receives a `tls` value. The test gives no `tls` value, so the test uses HTTP.

**Files:**
- Create: `server/app.js`
- Create: `public/control.html` (temporary content, Task 10 replaces it)
- Test: `test/app.test.js`

- [ ] **Step 1: Write the test that fails**

```js
import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import WebSocket from 'ws';
import { createApp } from '../server/app.js';
import { localDate } from '../server/names.js';

async function startApp(t) {
  const dir = await fs.mkdtemp(path.join(os.tmpdir(), 'onlycam-app-'));
  const app = createApp({ recordingsDir: dir, camUrl: 'https://laptop:8443/cam' });
  await new Promise((resolve) => app.server.listen(0, resolve));
  t.after(() => app.close());
  const port = app.server.address().port;
  return { dir, http: `http://127.0.0.1:${port}`, ws: `ws://127.0.0.1:${port}/ws` };
}

function open(url) {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(url);
    const inbox = [];
    ws.on('message', (raw) => inbox.push(JSON.parse(raw)));
    ws.on('open', () => resolve({ inbox, send: (msg) => ws.send(JSON.stringify(msg)) }));
    ws.on('error', reject);
  });
}

async function waitFor(inbox, predicate) {
  for (let i = 0; i < 200; i += 1) {
    const found = inbox.find(predicate);
    if (found) return found;
    await new Promise((resolve) => setTimeout(resolve, 10));
  }
  throw new Error('the expected message did not arrive');
}

const postChunk = (base, take, seq, text) =>
  fetch(`${base}/chunk?take=${encodeURIComponent(take.id)}&phone=p1&name=drums&seq=${seq}&ext=mp4`, { method: 'POST', body: text });

test('one take from record to file', async (t) => {
  const { dir, http, ws } = await startApp(t);
  const cam = await open(`${ws}?role=cam&id=p1`);
  const control = await open(`${ws}?role=control`);
  cam.send({ type: 'status', name: 'drums', facing: 'back', battery: null, ready: true, reason: '', recording: false });
  await waitFor(control.inbox, (msg) => msg.type === 'state' && msg.phones[0]?.ready);

  control.send({ type: 'record', name: 'song' });
  const { take } = await waitFor(cam.inbox, (msg) => msg.type === 'start');
  assert.equal(take.name, 'song');

  assert.equal((await postChunk(http, take, 0, 'aaa')).status, 200);
  assert.equal((await postChunk(http, take, 1, 'bbb')).status, 200);
  assert.equal((await postChunk(http, take, 1, 'bbb')).status, 200);
  assert.equal((await postChunk(http, take, 5, 'zzz')).status, 409);

  control.send({ type: 'stop' });
  await waitFor(cam.inbox, (msg) => msg.type === 'stop');
  const file = path.join(dir, localDate(), 'song', 'drums.mp4');
  assert.equal(await fs.readFile(file, 'utf8'), 'aaabbb');
});

test('chunk requests with bad values get an error status', async (t) => {
  const { http } = await startApp(t);
  const post = (query) => fetch(`${http}/chunk?${query}`, { method: 'POST', body: 'x' });
  assert.equal((await post('take=nothing&phone=p1&name=a&seq=0&ext=mp4')).status, 404);
  assert.equal((await post('take=nothing&phone=p1&name=a&seq=0&ext=exe')).status, 400);
  assert.equal((await post('take=nothing&phone=p1&name=a&seq=-1&ext=mp4')).status, 400);
  assert.equal((await post('take=nothing&name=a&seq=0&ext=mp4')).status, 400);
});

test('snapshot keeps the last picture of a phone', async (t) => {
  const { http } = await startApp(t);
  assert.equal((await fetch(`${http}/snapshot?phone=p1`)).status, 404);
  await fetch(`${http}/snapshot?phone=p1`, { method: 'POST', body: 'jpeg-1' });
  await fetch(`${http}/snapshot?phone=p1`, { method: 'POST', body: 'jpeg-2' });
  const res = await fetch(`${http}/snapshot?phone=p1`);
  assert.equal(res.headers.get('content-type'), 'image/jpeg');
  assert.equal(await res.text(), 'jpeg-2');
});

test('pages and the QR code are available', async (t) => {
  const { http } = await startApp(t);
  const page = await fetch(`${http}/`);
  assert.equal(page.status, 200);
  assert.match(page.headers.get('content-type'), /text\/html/);
  const qr = await fetch(`${http}/qr.svg`);
  assert.match(await qr.text(), /<svg/);
  assert.equal((await fetch(`${http}/../package.json`)).status, 404);
  assert.equal((await fetch(`${http}/nothing`)).status, 404);
});
```

- [ ] **Step 2: Write a temporary `public/control.html`**

```html
<!doctype html>
<title>onlyCam</title>
```

- [ ] **Step 3: Run the test**

Run: `node --test test/app.test.js`
Expected result: FAIL with `Cannot find module`.

- [ ] **Step 4: Write `server/app.js`**

```js
import http from 'node:http';
import https from 'node:https';
import fs from 'node:fs/promises';
import path from 'node:path';
import { WebSocketServer } from 'ws';
import QRCode from 'qrcode';
import { Hub } from './hub.js';
import { TakeStore } from './takeStore.js';

const PUBLIC_DIR = path.join(import.meta.dirname, '..', 'public');
// A fixed list: the server never makes a file path from the request address.
const STATIC = {
  '/': ['control.html', 'text/html; charset=utf-8'],
  '/cam': ['cam.html', 'text/html; charset=utf-8'],
  '/control.js': ['control.js', 'text/javascript; charset=utf-8'],
  '/cam.js': ['cam.js', 'text/javascript; charset=utf-8'],
  '/style.css': ['style.css', 'text/css; charset=utf-8'],
};
const MAX_BODY_BYTES = 32 * 1024 * 1024;

async function readBody(req) {
  const parts = [];
  let size = 0;
  for await (const part of req) {
    size += part.length;
    if (size > MAX_BODY_BYTES) throw Object.assign(new Error('body too large'), { status: 413 });
    parts.push(part);
  }
  return Buffer.concat(parts);
}

function sendJson(res, status, body) {
  res.writeHead(status, { 'content-type': 'application/json' });
  res.end(JSON.stringify(body));
}

function parseMessage(raw) {
  try {
    return JSON.parse(raw);
  } catch {
    return null;
  }
}

export function createApp({ recordingsDir, tls, camUrl = '' }) {
  const store = new TakeStore(recordingsDir);
  const hub = new Hub({ store, camUrl });
  const snapshots = new Map();

  async function handle(req, res) {
    const url = new URL(req.url, 'http://local');
    const query = url.searchParams;
    const route = `${req.method} ${url.pathname}`;

    if (req.method === 'GET' && STATIC[url.pathname]) {
      const [file, type] = STATIC[url.pathname];
      const body = await fs.readFile(path.join(PUBLIC_DIR, file));
      res.writeHead(200, { 'content-type': type, 'cache-control': 'no-store' });
      res.end(body);
      return;
    }
    if (route === 'GET /qr.svg') {
      res.writeHead(200, { 'content-type': 'image/svg+xml' });
      res.end(await QRCode.toString(camUrl || 'about:blank', { type: 'svg' }));
      return;
    }
    if (route === 'POST /chunk') {
      const seq = Number(query.get('seq'));
      const ext = query.get('ext');
      const phoneId = query.get('phone');
      if (!Number.isInteger(seq) || seq < 0 || !['mp4', 'webm'].includes(ext) || !phoneId) {
        sendJson(res, 400, { ok: false, error: 'bad request' });
        return;
      }
      const data = await readBody(req);
      const result = await store.appendChunk({ takeId: query.get('take'), phoneId, phoneName: query.get('name'), seq, ext, data });
      const status = result.ok ? 200 : result.error === 'gap' ? 409 : 404;
      sendJson(res, status, result);
      return;
    }
    if (route === 'POST /snapshot') {
      snapshots.set(query.get('phone'), await readBody(req));
      sendJson(res, 200, { ok: true });
      return;
    }
    if (route === 'GET /snapshot') {
      const image = snapshots.get(query.get('phone'));
      if (!image) {
        res.writeHead(404);
        res.end();
        return;
      }
      res.writeHead(200, { 'content-type': 'image/jpeg', 'cache-control': 'no-store' });
      res.end(image);
      return;
    }
    res.writeHead(404);
    res.end();
  }

  const listener = (req, res) => {
    handle(req, res).catch((err) => {
      console.error(err);
      if (!res.headersSent) res.writeHead(err.status ?? 500);
      res.end();
    });
  };
  const server = tls ? https.createServer(tls, listener) : http.createServer(listener);

  const wss = new WebSocketServer({ server, path: '/ws' });
  wss.on('connection', (ws, req) => {
    const query = new URL(req.url, 'http://local').searchParams;
    const send = (msg) => {
      if (ws.readyState === ws.OPEN) ws.send(JSON.stringify(msg));
    };
    const report = (err) => console.error(err);
    ws.on('error', report);

    if (query.get('role') === 'control') {
      hub.controlConnected(send).catch(report);
      ws.on('message', (raw) => {
        const msg = parseMessage(raw);
        if (msg?.type === 'record') hub.record(msg.name).catch(report);
        if (msg?.type === 'stop') Promise.resolve(hub.stop()).catch(report);
      });
      ws.on('close', () => hub.controlDisconnected(send));
      return;
    }

    const id = query.get('id');
    if (query.get('role') !== 'cam' || !id) {
      ws.close();
      return;
    }
    Promise.resolve(hub.camConnected(id, send)).catch(report);
    ws.on('message', (raw) => {
      const msg = parseMessage(raw);
      if (msg) Promise.resolve(hub.camMessage(id, msg)).catch(report);
    });
    ws.on('close', () => Promise.resolve(hub.camDisconnected(id, send)).catch(report));
  });

  const timer = setInterval(() => Promise.resolve(hub.tick()).catch(console.error), 1000);

  const close = () =>
    new Promise((resolve) => {
      clearInterval(timer);
      for (const client of wss.clients) client.terminate();
      wss.close();
      server.close(resolve);
    });

  return { server, hub, store, close };
}
```

- [ ] **Step 5: Run the test again**

Run: `node --test test/app.test.js`
Expected result: 4 tests pass.

- [ ] **Step 6: Run all tests**

Run: `npm test`
Expected result: 28 tests pass and 0 tests fail.

- [ ] **Step 7: Checkpoint**

Do not commit. Continue with Task 8.

---

### Task 8: Server start file

**Files:**
- Create: `server/index.js`

- [ ] **Step 1: Write `server/index.js`**

```js
import path from 'node:path';
import { createApp } from './app.js';
import { ensureCert } from './cert.js';
import { lanAddress } from './lanAddress.js';

const host = process.env.HOST ?? lanAddress();
const port = Number(process.env.PORT ?? 8443);
const root = path.join(import.meta.dirname, '..');
const camUrl = `https://${host}:${port}/cam`;

const { server } = createApp({
  recordingsDir: path.join(root, 'recordings'),
  tls: ensureCert(path.join(root, '.cert'), host),
  camUrl,
});

server.listen(port, () => {
  console.log(`Control page: https://localhost:${port}/`);
  console.log(`Camera page:  ${camUrl}`);
  console.log(`Clips:        ${path.join(root, 'recordings')}`);
});
```

- [ ] **Step 2: Start the server and examine it**

Run this command in one terminal: `npm start`
Expected result: the terminal shows the three lines with the addresses.

Run this command in a second terminal: `curl -sk https://localhost:8443/qr.svg | head -c 100`
Expected result: the output starts with `<svg`.

Stop the server with Ctrl+C.

- [ ] **Step 3: Checkpoint**

Do not commit. Continue with Task 9.

---

### Task 9: Camera page

The camera page has no automated tests, because it needs a real camera. Task 11 tests it on real phones.

**Files:**
- Create: `public/cam.html`
- Create: `public/cam.js`
- Create: `public/style.css`

- [ ] **Step 1: Write `public/cam.html`**

```html
<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
<title>onlyCam camera</title>
<link rel="stylesheet" href="/style.css">
</head>
<body class="cam">
<video id="preview" autoplay muted playsinline></video>
<div id="rec" hidden>REC</div>
<div id="panel">
  <input id="name" placeholder="Phone name, for example drums" maxlength="40" autocomplete="off">
  <select id="facing">
    <option value="back">Back camera</option>
    <option value="front">Front camera</option>
  </select>
  <p id="status">Starting</p>
</div>
<script type="module" src="/cam.js"></script>
</body>
</html>
```

- [ ] **Step 2: Write `public/cam.js`**

```js
const MIME_TYPES = ['video/mp4;codecs=avc1.42E01E,mp4a.40.2', 'video/mp4', 'video/webm;codecs=vp9,opus', 'video/webm'];
const SILENCE_LIMIT_MS = 3000;

const $ = (id) => document.getElementById(id);
const preview = $('preview');
const nameEl = $('name');
const facingEl = $('facing');
const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

const phoneId = localStorage.getItem('phoneId') ?? crypto.randomUUID();
localStorage.setItem('phoneId', phoneId);
nameEl.value = localStorage.getItem('phoneName') ?? '';
facingEl.value = localStorage.getItem('facing') ?? 'back';

const state = {
  stream: null,
  ready: false,
  reason: 'starting',
  battery: null,
  recorder: null,
  take: null,
  startTimer: null,
  ws: null,
  lastPong: 0,
  offset: 0, // server clock minus phone clock, in milliseconds
  bestRtt: Infinity,
};

// ---- Status ----

function send(msg) {
  if (state.ws?.readyState === WebSocket.OPEN) state.ws.send(JSON.stringify(msg));
}

function sendStatus() {
  let text = state.ready ? 'Ready' : state.reason;
  if (state.recorder) text = `Recording ${state.take.name}`;
  if (queue.length > 2) text += `. ${queue.length} chunks to send. Keep this page open.`;
  $('status').textContent = text;
  $('rec').hidden = !state.recorder;
  facingEl.disabled = Boolean(state.recorder);
  send({
    type: 'status',
    name: nameEl.value,
    facing: facingEl.value,
    battery: state.battery,
    ready: state.ready,
    reason: state.reason,
    recording: Boolean(state.recorder),
  });
}

// ---- Camera ----

async function openCamera() {
  state.stream?.getTracks().forEach((track) => track.stop());
  state.stream = null;
  state.ready = false;
  try {
    state.stream = await navigator.mediaDevices.getUserMedia({
      video: {
        facingMode: { ideal: facingEl.value === 'front' ? 'user' : 'environment' },
        width: { ideal: 1920 },
        height: { ideal: 1080 },
        frameRate: { ideal: 30 },
      },
      // The phone records music, so it must not change the sound.
      audio: { echoCancellation: false, noiseSuppression: false, autoGainControl: false },
    });
    preview.srcObject = state.stream;
    preview.classList.toggle('mirror', facingEl.value === 'front');
    state.ready = true;
    state.reason = '';
  } catch (err) {
    state.reason = err.name === 'NotAllowedError' ? 'no camera permission' : `camera error: ${err.name}`;
  }
  sendStatus();
}

// ---- Chunk queue ----
// One chunk at a time, in sequence. A chunk stays in the queue until the server accepts it.

const queue = [];
let uploading = false;

async function pump() {
  if (uploading) return;
  uploading = true;
  while (queue.length > 0) {
    const item = queue[0];
    const params = new URLSearchParams({ take: item.takeId, phone: phoneId, name: item.name, seq: item.seq, ext: item.ext });
    try {
      const res = await fetch(`/chunk?${params}`, { method: 'POST', body: item.data, signal: AbortSignal.timeout(10000) });
      // A 4xx status does not change on a second try, for example after a server restart.
      if (res.ok || (res.status >= 400 && res.status < 500)) queue.shift();
      else await sleep(1000);
    } catch {
      await sleep(1000);
    }
  }
  uploading = false;
  sendStatus();
}

// ---- Recording ----

function scheduleStart(take) {
  if (!state.ready || state.recorder || state.startTimer) return;
  const delay = take.startAt - (Date.now() + state.offset);
  state.startTimer = setTimeout(() => {
    state.startTimer = null;
    startRecording(take);
  }, Math.max(0, delay));
}

function startRecording(take) {
  const mimeType = MIME_TYPES.find((type) => MediaRecorder.isTypeSupported(type));
  if (!mimeType) {
    state.ready = false;
    state.reason = 'this browser cannot record video';
    sendStatus();
    return;
  }
  const recorder = new MediaRecorder(state.stream, { mimeType, videoBitsPerSecond: 8_000_000 });
  const clip = { takeId: take.id, name: nameEl.value, ext: mimeType.startsWith('video/mp4') ? 'mp4' : 'webm' };
  let seq = 0;
  recorder.ondataavailable = (event) => {
    if (event.data.size === 0) return;
    queue.push({ ...clip, seq, data: event.data });
    seq += 1;
    pump();
  };
  // The browser stops the recorder itself when the camera stops, for example when the phone locks.
  recorder.onstop = () => {
    if (state.recorder !== recorder) return;
    state.recorder = null;
    state.take = null;
    sendStatus();
  };
  recorder.start(1000);
  state.recorder = recorder;
  state.take = take;
  sendStatus();
}

function stopRecording() {
  clearTimeout(state.startTimer);
  state.startTimer = null;
  const recorder = state.recorder;
  if (!recorder) return;
  state.recorder = null;
  state.take = null;
  if (recorder.state !== 'inactive') recorder.stop(); // sends the last chunk
  sendStatus();
}

// ---- Server connection ----

function onMessage(msg) {
  if (msg.type === 'pong') {
    const now = Date.now();
    const rtt = now - msg.t0;
    state.lastPong = now;
    // The sample with the shortest travel time gives the best clock difference.
    if (rtt <= state.bestRtt) {
      state.bestRtt = rtt;
      state.offset = msg.serverTime + rtt / 2 - now;
    }
    state.bestRtt += 1; // an old sample slowly loses its value, so clock drift cannot stay
  }
  if (msg.type === 'start') scheduleStart(msg.take);
  if (msg.type === 'stop') stopRecording();
  // The phone missed a stop message while it had no connection.
  if (msg.type === 'welcome' && state.recorder && msg.take?.id !== state.take.id) stopRecording();
}

function connect() {
  const scheme = location.protocol === 'https:' ? 'wss' : 'ws';
  const ws = new WebSocket(`${scheme}://${location.host}/ws?role=cam&id=${encodeURIComponent(phoneId)}`);
  state.ws = ws;
  state.lastPong = Date.now();
  ws.onopen = () => sendStatus();
  ws.onmessage = (event) => onMessage(JSON.parse(event.data));
  ws.onclose = () => {
    if (state.ws === ws) setTimeout(connect, 1000);
  };
}

setInterval(() => {
  // A connection through lost Wi-Fi does not close itself, so the page measures silence.
  if (Date.now() - state.lastPong > SILENCE_LIMIT_MS) {
    const old = state.ws;
    state.ws = null;
    if (old) {
      old.onclose = null;
      old.close();
    }
    connect();
    return;
  }
  send({ type: 'ping', t0: Date.now() });
}, 1000);

// ---- Tile picture ----

const canvas = document.createElement('canvas');
setInterval(() => {
  if (!state.ready || preview.videoWidth === 0) return;
  canvas.width = 320;
  canvas.height = Math.round((320 * preview.videoHeight) / preview.videoWidth);
  canvas.getContext('2d').drawImage(preview, 0, 0, canvas.width, canvas.height);
  canvas.toBlob(
    (blob) => {
      if (blob) fetch(`/snapshot?phone=${encodeURIComponent(phoneId)}`, { method: 'POST', body: blob }).catch(() => {});
    },
    'image/jpeg',
    0.6,
  );
}, 1000);

// ---- Screen and battery ----

async function keepScreenOn() {
  try {
    await navigator.wakeLock?.request('screen');
  } catch {
    // The browser refuses the request when the page is not visible. The next visibility event tries again.
  }
}
document.addEventListener('visibilitychange', () => {
  if (document.visibilityState === 'visible') keepScreenOn();
});

navigator.getBattery?.().then((battery) => {
  const update = () => {
    state.battery = Math.round(battery.level * 100);
    sendStatus();
  };
  battery.addEventListener('levelchange', update);
  update();
});

// ---- Controls ----

nameEl.addEventListener('change', () => {
  localStorage.setItem('phoneName', nameEl.value);
  sendStatus();
});
facingEl.addEventListener('change', () => {
  localStorage.setItem('facing', facingEl.value);
  openCamera();
});

connect();
openCamera();
keepScreenOn();
```

- [ ] **Step 3: Write `public/style.css`**

```css
* { box-sizing: border-box; }
body { margin: 0; font: 16px/1.4 system-ui, sans-serif; background: #111; color: #eee; }
input, select, button { font: inherit; padding: 0.5rem 0.75rem; border-radius: 6px; border: 1px solid #555; background: #222; color: #eee; }

/* Camera page */
.cam #preview { position: fixed; inset: 0; width: 100%; height: 100%; object-fit: contain; background: #000; }
.cam #preview.mirror { transform: scaleX(-1); }
.cam #rec { position: fixed; top: 1rem; right: 1rem; padding: 0.25rem 0.75rem; border-radius: 6px; background: #d22; font-weight: 700; }
.cam #panel { position: fixed; left: 0; right: 0; bottom: 0; display: grid; gap: 0.5rem; padding: 1rem; background: rgb(0 0 0 / 60%); }
.cam #status { margin: 0; }

/* Control page */
.control header { display: flex; gap: 0.75rem; align-items: center; padding: 1rem; position: sticky; top: 0; background: #111; }
.control #takeName { flex: 1; max-width: 20rem; }
.control #record { min-width: 8rem; background: #2a2; border-color: #2a2; font-weight: 700; }
.control #record.active { background: #d22; border-color: #d22; }
.control #record:disabled { background: #333; border-color: #555; color: #888; }
.control #grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: 1rem; padding: 1rem; }
.control .tile { position: relative; margin: 0; border: 3px solid #333; border-radius: 8px; overflow: hidden; background: #000; }
.control .tile img { display: block; width: 100%; aspect-ratio: 16 / 9; object-fit: contain; }
.control .tile figcaption { padding: 0.5rem; background: #1b1b1b; }
.control .tile.recording::after { content: ""; position: absolute; top: 0.5rem; right: 0.5rem; width: 1rem; height: 1rem; border-radius: 50%; background: #d22; }
.control .tile.offline { border-color: #d22; }
.control .tile.offline img { opacity: 0.35; }
.control aside { padding: 1rem; }
.control #qr { width: 200px; background: #fff; border-radius: 8px; }
```

- [ ] **Step 4: Run all tests**

Run: `npm test`
Expected result: 28 tests pass.

- [ ] **Step 5: Checkpoint**

Do not commit. Continue with Task 10.

---

### Task 10: Control page

**Files:**
- Replace: `public/control.html` (Task 7 wrote temporary content)
- Create: `public/control.js`

- [ ] **Step 1: Replace `public/control.html`**

```html
<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>onlyCam control</title>
<link rel="stylesheet" href="/style.css">
</head>
<body class="control">
<header>
  <input id="takeName" maxlength="40" autocomplete="off" aria-label="Take name">
  <button id="record" disabled>Record</button>
  <span id="takeStatus">Connecting</span>
</header>
<main id="grid"></main>
<aside>
  <p>Scan this code with each phone:</p>
  <img id="qr" src="/qr.svg" alt="QR code of the camera page address">
  <p id="camUrl"></p>
</aside>
<script type="module" src="/control.js"></script>
</body>
</html>
```

- [ ] **Step 2: Write `public/control.js`**

```js
const $ = (id) => document.getElementById(id);
const recordButton = $('record');
const takeNameEl = $('takeName');

let current = { phones: [], take: null, nextTakeName: '', camUrl: '' };
let ws;
const tiles = new Map();

function tileFor(id) {
  let tile = tiles.get(id);
  if (!tile) {
    const root = document.createElement('figure');
    root.className = 'tile';
    const img = document.createElement('img');
    img.alt = '';
    const caption = document.createElement('figcaption');
    root.append(img, caption);
    $('grid').append(root);
    tile = { root, img, caption };
    tiles.set(id, tile);
  }
  return tile;
}

function render() {
  for (const phone of current.phones) {
    const tile = tileFor(phone.id);
    tile.root.classList.toggle('offline', !phone.connected);
    tile.root.classList.toggle('recording', phone.connected && phone.recording);
    const parts = [phone.name || 'phone', `${phone.facing} camera`];
    if (phone.battery !== null) parts.push(`${phone.battery}%`);
    if (!phone.connected) parts.push('no connection');
    else if (!phone.ready) parts.push(phone.reason);
    // textContent, not innerHTML: a phone name is text from a different device.
    tile.caption.textContent = parts.join(' · ');
  }
  const readyCount = current.phones.filter((phone) => phone.connected && phone.ready).length;
  const inTake = Boolean(current.take);
  recordButton.textContent = inTake ? 'Stop' : 'Record';
  recordButton.classList.toggle('active', inTake);
  recordButton.disabled = !inTake && readyCount === 0;
  takeNameEl.placeholder = current.nextTakeName;
  takeNameEl.disabled = inTake;
  $('takeStatus').textContent = inTake
    ? `Recording ${current.take.name}`
    : `${readyCount} of ${current.phones.length} phones ready`;
  $('camUrl').textContent = current.camUrl;
}

function connect() {
  const scheme = location.protocol === 'https:' ? 'wss' : 'ws';
  ws = new WebSocket(`${scheme}://${location.host}/ws?role=control`);
  ws.onmessage = (event) => {
    const msg = JSON.parse(event.data);
    if (msg.type !== 'state') return;
    current = msg;
    render();
  };
  ws.onclose = () => {
    recordButton.disabled = true;
    $('takeStatus').textContent = 'No connection to the server';
    setTimeout(connect, 1000);
  };
}

recordButton.addEventListener('click', () => {
  if (ws.readyState !== WebSocket.OPEN) return;
  if (current.take) {
    ws.send(JSON.stringify({ type: 'stop' }));
  } else {
    ws.send(JSON.stringify({ type: 'record', name: takeNameEl.value }));
    takeNameEl.value = '';
  }
});

setInterval(() => {
  for (const phone of current.phones) {
    if (!phone.connected) continue;
    tiles.get(phone.id).img.src = `/snapshot?phone=${encodeURIComponent(phone.id)}&t=${Date.now()}`;
  }
}, 1000);

connect();
```

- [ ] **Step 3: Run all tests**

Run: `npm test`
Expected result: 28 tests pass.

- [ ] **Step 4: Examine the control page on the laptop**

1. Run: `npm start`
2. Open `https://localhost:8443/` in Chrome on the laptop.
3. Accept the certificate warning.
4. Make sure that the page shows the QR code, the camera page address, and `0 of 0 phones ready`.
5. Make sure that the Record button does not operate.
6. Open `https://localhost:8443/cam` in a second tab and permit camera access.
7. Go back to the first tab. Make sure that one tile shows the laptop camera picture.
8. Type `test` in the take name field. Press Record. Wait 5 seconds. Press Stop.
9. Run: `ffprobe -v error -show_entries format=duration -of compact recordings/*/test/*`
10. Expected result: the duration is between 4 and 7 seconds.

A browser stops timers in a tab that is not visible. Keep the camera tab in a separate window during step 8.

- [ ] **Step 5: Checkpoint**

Do not commit. Continue with Task 11.

---

### Task 11: Operator instructions and full test

**Files:**
- Create: `README.md`
- Delete: `spike/` (after the full test passes)

- [ ] **Step 1: Write `README.md`**

Use the `asd-ste100` skill in Strict mode for this file. Run `scripts/ste-lint.py` on the file. The result must be 0 hard violations.

````markdown
# onlyCam

onlyCam starts and stops the video recording on many phones with one button on a laptop.
The laptop receives all clips through the Wi-Fi network.

## Requirements

- A laptop with Node 24 and OpenSSL.
- A Wi-Fi router. The router does not need an internet connection.
- Phones with Safari on iOS 16.4 or later, or with a recent Chrome version on Android.

## Installation

Run this command one time:

```bash
npm install
```

## Operation

1. Connect the laptop and all phones to the same Wi-Fi network.
2. Run `npm start` on the laptop.
3. Open `https://localhost:8443/` on the laptop and accept the certificate warning.
4. Scan the QR code with each phone and accept the certificate warning.
5. Permit camera access and microphone access on each phone.
6. Type a phone name and select the front camera or the back camera.
7. Put each phone on its stand. Keep the camera page open.
8. Type a take name on the laptop, or keep the automatic name.
9. Press Record. Press Stop when the take ends.
10. Wait until no phone shows "chunks to send".

The clips are in `recordings/<date>/<take name>/<phone name>.mp4`.

## Limits

- The phones start in a range of approximately 0.2 seconds. Align the clips with the audio in the video editor.
- A phone records only while the camera page is open and the screen is on.
- An old Android Chrome version supplies WebM files. Convert a WebM file with this command:

```bash
ffmpeg -i drums.webm -c:v libx264 -crf 18 -c:a aac drums.mp4
```

- All devices on the Wi-Fi network can open the control page. Use a network that only the band uses.

## Tests

```bash
npm test
```
````

- [ ] **Step 2: Do the full test with all phones**

The owner does this step with the phones and the router of the band.

1. Start the server and connect all phones as the README tells you.
2. Make sure that each phone has a tile with a picture and the correct name.
3. Select the front camera on one phone. Make sure that its tile shows the front camera.
4. Record a take of 3 minutes with music.
5. During the take, set one phone to airplane mode for 20 seconds, then connect it again.
6. Make sure that the tile of that phone shows a red border, then a normal border.
7. Press Stop. Wait until no phone shows "chunks to send".
8. Run the `ffprobe` loop from Task 3 Step 5 on the files in the take folder.
9. Expected result: each file has a duration of 3 minutes, to 2 seconds, and shows `decode ok`.
10. Record a second take. During the take, lock one phone with its power button.
11. Expected result: the tile of that phone shows a red border, and its file contains the video before the lock.
12. Put all clips of the first take in the video editor. Align them with the audio.
13. Expected result: the start times of the clips are in a range of 0.5 seconds.

- [ ] **Step 3: Delete the spike**

Run: `rm -r spike`

Then delete the `"spike": "node spike/server.js",` line from `package.json` and the `spike/out/` line from `.gitignore`.

- [ ] **Step 4: Run all tests**

Run: `npm test`
Expected result: 28 tests pass.

- [ ] **Step 5: Code review**

Run the standard code review and `/thermo-code-quality-review` on all files. Correct all findings.

- [ ] **Step 6: Checkpoint**

Do not commit. Tell the owner that the work is complete and give the results of the full test.

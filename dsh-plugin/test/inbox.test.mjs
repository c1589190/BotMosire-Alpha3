import assert from 'node:assert/strict'
import { mkdtempSync, readFileSync, writeFileSync } from 'node:fs'
import { hostname, tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'node:test'

import { apply, createInboxClient, inboxStatePaths, renderPanel, SseParser } from '../lib/inbox.js'
/** Write a jar-shaped .bma3env and return its path (D-063: the plugin only reads it). */
function tokenEnvFile(value = 'secret') {
  const dir = mkdtempSync(join(tmpdir(), 'bma3-inbox-token-'))
  const file = join(dir, '.bma3env')
  writeFileSync(file, `MCP_TOKEN=mcp-${value}\nINBOX_TOKEN=${value}\n`)
  return file
}

/** A complete, identity-guarded ACK response matching the Task 1 server contract. */
function completeAck(body, { ackedRevision = Number(body.revision) } = {}) {
  return {
    ok: true,
    status: 200,
    json: async () => ({
      ackedRevision,
      ackedItemIds: [...body.itemIds],
      alreadyAckedItemIds: [],
      missingItemIds: [],
      inboxIdentity: body.inboxIdentity,
      complete: true,
    }),
  }
}

async function waitFor(predicate, message = 'condition', timeout = 2500) {
  const deadline = Date.now() + timeout
  while (Date.now() < deadline) {
    if (await predicate()) return
    await new Promise((resolve) => setTimeout(resolve, 5))
  }
  throw new Error(`timed out waiting for ${message}`)
}

/** Empty panel used by the post-ACK fresh verification call. */
function emptyPanel(identity, pushRevision) {
  return {
    ok: true,
    status: 200,
    json: async () => ({
      inboxId: 'bma3',
      revision: pushRevision,
      pushRevision,
      totalItems: 0,
      omittedItems: 0,
      includeOmittedCount: true,
      items: [],
      inboxIdentity: identity,
    }),
  }
}


test('renderPanel shows bounded windows, source labels and relation markers', () => {
  const text = renderPanel({
    inboxId: 'bma3',
    revision: 42,
    totalItems: 3,
    omittedItems: 1,
    items: [
      {
        source: 'qq_group/bot-1/955432692',
        sourceLabel: 'QQ群 955432692',
        priority: 300,
        totalMessages: 128,
        omittedMessages: 122,
        attention: { directMentions: 2, latestSource: 'qq_group/bot-1/955432692', latestSeq: 42 },
        entries: [
          { line: '[20:08] #101 LvtN：欢迎回来？ [@3924945183] [图片]' },
        ],
      },
    ],
  })
  assert.match(text, /^\[INBOX_PANEL\] inbox=bma3 rev=42 push=0 unread=3 items=1\/3 · ACK 由插件负责/)
  assert.match(text, /\[QQ群 955432692\] #1 priority=300 total=128 shown=1/)
  assert.match(text, /\[@3924945183\]/)
  assert.match(text, /\[图片\]/)
  assert.match(text, /省略 122 条/)
  assert.match(text, /本批有 2 条直接点名，其中 2 条未显示。最近一次 source="qq_group\/bot-1\/955432692" seq=42/)
  assert.match(text, /可用 inbox_items 查看更多/)
  assert.match(text, /另有 1 条未显示/)
  assert.doesNotMatch(text, /history|完整内容在服务端|请调用 inbox_list/)
})

test('SseParser handles frames split across chunks', () => {
  const events = []
  const parser = new SseParser((event) => events.push(event))
  parser.push('id: 7\nevent: panel\ndata: {"rev')
  parser.push('ision":7}\n\nid: 8\nevent: heartbeat\ndata: {"revision":8}\n\n')
  assert.equal(events.length, 2)
  assert.equal(events[0].event, 'panel')
  assert.equal(events[0].id, '7')
  assert.deepEqual(JSON.parse(events[0].data), { revision: 7 })
  assert.equal(events[1].event, 'heartbeat')
})

test('managed Inbox changes endpoint without replacing the tool, binding or state lock', async () => {
  const dir = mkdtempSync(join(tmpdir(), 'bma3-inbox-backend-'))
  const stateFile = join(dir, 'state.json')
  const calls = []
  const definition = []
  const ctx = {
    agents: { get: () => undefined, list: () => [] },
    tools: { register: (tool) => { definition.push(tool); return () => {} } },
    effect: (callback) => callback(),
  }
  const fetchImpl = (url, init) => {
    if (!url.endsWith('/events')) return Promise.resolve(
      { ok: true, status: 200, json: async () => ({ processId: 'probe' }) },
    )
    calls.push({ url, signal: init.signal })
    return new Promise((_, reject) => init.signal.addEventListener(
      'abort', () => reject(init.signal.reason), { once: true },
    ))
  }
  const client = apply(ctx, { stateFile, fetchImpl }, undefined, true)
  try {
    const tool = definition[0]
    assert.equal(client.status().targetError, 'backend_offline')
    assert.equal(calls.length, 0)
    await tool.execute({ action: 'bind', sessionId: 'session-offline' })
    const first = { inboxUrl: 'http://127.0.0.1:18766', inboxId: 'bma3', inboxFingerprint: 'a'.repeat(64) }
    const second = { ...first, inboxUrl: 'http://127.0.0.1:18767' }
    client.setBackend(first)
    await waitFor(() => calls.length === 1, 'first endpoint')
    client.setBackend(null)
    assert.equal(calls[0].signal.aborted, true)
    assert.equal(client.status().targetError, 'backend_offline')
    client.setBackend(second)
    await waitFor(() => calls.length === 2, 'second endpoint')
    assert.match(calls[1].url, /18767/)
    assert.equal(JSON.parse((await tool.execute()).text).targetSessionId, 'session-offline')
    assert.equal(definition.length, 1)

    client.stop()
    client.setBackend(first)
    assert.equal(client.status().running, false)
    assert.equal(client.status().stopped, true)
    assert.equal(calls.length, 2)
  } finally {
    client.dispose()
  }
})

test('managed Inbox recovers an abandoned lock only after its owned JAR handshake', { skip: process.platform !== 'linux' }, () => {
  const stateFile = join(mkdtempSync(join(tmpdir(), 'bma3-inbox-lock-recovery-')), 'state.json')
  const config = { stateFile, reclaimManagedLock: true }
  const old = createInboxClient({}, config, undefined, undefined, true)
  old.bind('session-before-crash')
  old.stop()
  old.dispose()
  writeFileSync(inboxStatePaths(config).lock, JSON.stringify({
    managed: true, host: hostname(), token: 'abandoned-marker', pid: 2147483647,
  }), { mode: 0o600 })

  const client = createInboxClient({}, config, undefined, undefined, true)
  try {
    assert.equal(client.status().lockError, 'state_lock_held')
    const endpoint = { inboxUrl: 'http://127.0.0.1:18766', inboxId: 'bma3' }
    client.setBackend(endpoint)
    assert.equal(client.status().lockError, 'state_lock_held')
    client.setBackend({ ...endpoint, inboxFingerprint: 'a'.repeat(64) })
    assert.equal(client.status().lockError, null)
    assert.equal(client.status().targetSessionId, 'session-before-crash')
    assert.equal(client.status().stopped, true)
    assert.equal(client.status().persistence.lockHeld, true)
  } finally {
    client.dispose()
  }
})

test('apply exposes one-panel tools and does not leak the token', async () => {
  const definitions = []
  const ctx = {
    tools: { register: (definition) => { definitions.push(definition); return () => {} } },
    effect: (callback) => callback(),
    agents: { get: () => undefined, list: () => [] },
  }
  const calls = []
  const fetchImpl = async (url, init) => {
    calls.push({ url, init })
    return {
      ok: true,
      status: 200,
      async json() { return { ackedRevision: 42 } },
    }
  }
  const client = apply(ctx, {
    autoStart: false,
    baseUrl: 'http://127.0.0.1:18766',
    inboxId: 'bma3',
    envFile: tokenEnvFile('secret-token'),
    fetchImpl,
    persistState: false,
  })
  assert.deepEqual(definitions.map((definition) => definition.name).sort(), ['bma3_inbox'])
  const inbox = definitions[0]

  const initial = JSON.parse((await inbox.execute({}, { agent: { id: 'session-1' } })).text)
  assert.equal(initial.action, 'status')
  assert.equal(initial.callingSession, 'session-1')
  assert.equal(initial.running, false, 'autoStart:false ⇒ 未启动')
  assert.equal(initial.paused, false)
  assert.equal(initial.config.tokenSource, 'env-file', 'token 只来自 jar 生成的 .bma3env（D-063）')
  assert.equal(initial.config.inboxId, 'bma3')

  const bound = JSON.parse((await inbox.execute({ action: 'bind' }, { agent: { id: 'session-1' } })).text)
  assert.equal(bound.targetSessionId, 'session-1')
  assert.equal(bound.thisSessionIsTarget, true)

  const other = JSON.parse((await inbox.execute({ action: 'status' }, { agent: { id: 'session-2' } })).text)
  assert.equal(other.thisSessionIsTarget, false, '别的会话要能看出自己不是目标')

  const paused = JSON.parse((await inbox.execute({ action: 'pause' }, { agent: { id: 'session-1' } })).text)
  assert.equal(paused.paused, true)
  assert.equal(JSON.parse((await inbox.execute({ action: 'resume' }, {})).text).paused, false)
  assert.equal(JSON.parse((await inbox.execute({ action: 'unbind' }, {})).text).targetSessionId, null)

  const ack = JSON.parse((await inbox.execute({ action: 'ack' }, { agent: { id: 'session-1' } })).text)
  assert.equal(ack.pendingAck, null)
  assert.equal(ack.ackedRevision, 0)
  assert.equal(
    calls.find((call) => /\/v1\/inboxes\/bma3\/ack$/.test(call.url)),
    undefined,
    'ack 动作不能再退化成 revision-only ACK',
  )
  await client.heartbeat()
  const heartbeatCall = calls.find((call) => call.url.endsWith('/plugin/heartbeat'))
  assert.equal(heartbeatCall.init.headers.Authorization, 'Bearer secret-token')
  await assert.rejects(
    () => inbox.execute({ action: 'discard' }, { agent: { id: 'session-1' } }),
    /confirm|确认/u,
  )
  const discarded = JSON.parse(
    (await inbox.execute({ action: 'discard', confirm: true }, { agent: { id: 'session-1' } })).text,
  )
  assert.equal(discarded.action, 'discard')
  assert.match(discarded.message, /没有待 ACK/u)
  await assert.rejects(
    () => inbox.execute({ action: 'accept-identity' }, { agent: { id: 'session-1' } }),
    /confirm|确认/u,
  )
  assert.doesNotMatch(JSON.stringify(client.status()), /secret-token/)
})


test('one SSE panel wakes an idle agent and advances the cursor', async () => {
  const stateFile = join(mkdtempSync(join(tmpdir(), 'bma3-inbox-inject-')), 'state.json')
  const messages = []
  const agent = {
    id: 'session-1',
    status: 'idle',
    followup(message) { messages.push(message) },
  }
  const ctx = { agents: { get: () => agent, list: () => [agent] } }
  let controller
  let ackCalls = 0
  const ackBodies = []
  const body = new ReadableStream({
    start(next) { controller = next },
  })
  const fetchImpl = async (url, init) => {
    if (url.endsWith('/events')) {
      return { ok: true, status: 200, body }
    }
    if (url.endsWith('/ack')) {
      ackCalls += 1
      ackBodies.push(JSON.parse(init.body))
      return completeAck(JSON.parse(init.body), { ackedRevision: 7 })
    }
    if (url.endsWith('/panel')) return emptyPanel('inb_test_one', 7)
    if (url.endsWith('/plugin/heartbeat')) {
      return { ok: true, status: 200, json: async () => ({ mcpStartId: 'mcp-1' }) }
    }
    throw new Error(`unexpected URL ${url}`)
  }
  const client = createInboxClient(ctx, {
    baseUrl: 'http://127.0.0.1:18766',
    inboxId: 'bma3',
    envFile: tokenEnvFile('secret'),
    fetchImpl,
    pumpMs: 10,
    stateFile,
  })
  try {
    client.start()
    controller.enqueue(new TextEncoder().encode(
      'id: 7\nevent: panel\ndata: ' + JSON.stringify({
        inboxId: 'bma3',
        revision: 7,
        pushRevision: 7,
        inboxIdentity: 'inb_test_one',
        totalItems: 1,
        includeOmittedCount: true,
        items: [{
          id: 'itm-test-1',
          frozenRevision: 7,
          source: 'qq_group/bot-1/955432692',
          sourceLabel: 'QQ群 955432692',
          priority: 300,
          totalMessages: 2,
          omittedMessages: 0,
          entries: [{ line: '[20:08] #101 LvtN：欢迎回来？ [@3924945183]' }],
        }],
      }) + '\n\n'))
    const deadline = Date.now() + 2000
    while (messages.length === 0 && Date.now() < deadline) {
      await new Promise((resolve) => setTimeout(resolve, 10))
    }
    assert.equal(messages.length, 1)
    assert.match(messages[0].content[0].text, /^\[INBOX_PANEL\]/)
    assert.match(messages[0].content[0].text, /QQ群 955432692/)
    assert.match(messages[0].content[0].text, /\[@3924945183\]/)
    await waitFor(() => ackCalls === 1, 'guarded ACK')
    assert.equal(ackBodies.at(-1).itemIds?.length, 1, 'ack 必须带上面板里实际显示的 itemIds')
    assert.equal(ackBodies.at(-1).inboxIdentity, 'inb_test_one')
  } finally {
    client.dispose()
    controller.close()
  }
})

test('pause stops injection without dropping the SSE, resume picks the next panel up', async () => {
  const stateFile = join(mkdtempSync(join(tmpdir(), 'bma3-inbox-pause-')), 'state.json')
  const messages = []
  const agent = {
    id: 'session-1',
    status: 'idle',
    followup(message) { messages.push(message) },
  }
  const ctx = { agents: { get: () => agent, list: () => [agent] } }
  let controller
  let ackCalls = 0
  const body = new ReadableStream({ start(next) { controller = next } })
  const fetchImpl = async (url, init) => {
    if (url.endsWith('/events')) return { ok: true, status: 200, body }
    if (url.endsWith('/ack')) {
      ackCalls += 1
      return completeAck(JSON.parse(init.body), { ackedRevision: 9 })
    }
    if (url.endsWith('/panel')) return emptyPanel('inb_test_pause', 9)
    if (url.endsWith('/plugin/heartbeat')) {
      return { ok: true, status: 200, json: async () => ({ mcpStartId: 'mcp-1' }) }
    }
    throw new Error(`unexpected URL ${url}`)
  }
  const client = createInboxClient(ctx, {
    baseUrl: 'http://127.0.0.1:18766',
    inboxId: 'bma3',
    envFile: tokenEnvFile('secret'),
    fetchImpl,
    pumpMs: 10,
    stateFile,
  })
  const panel = (revision) => 'id: ' + revision + '\nevent: panel\ndata: ' + JSON.stringify({
    inboxId: 'bma3', revision, pushRevision: revision, inboxIdentity: 'inb_test_pause',
    totalItems: 1, includeOmittedCount: true,
    items: [{
      id: 'itm-test-' + revision, frozenRevision: revision,
      source: 'qq_group/bot-1/1', sourceLabel: 'QQ群 1', priority: 300,
      totalMessages: 1, omittedMessages: 0, entries: [{ line: '[12:00] #1 A：hi' }],
    }],
  }) + '\n\n'
  try {
    client.start()
    client.pause()
    controller.enqueue(new TextEncoder().encode(panel(8)))
    await new Promise((resolve) => setTimeout(resolve, 200))
    assert.equal(messages.length, 0, '暂停期间不能注入')
    assert.equal(ackCalls, 0, '暂停期间不能自己 ack（否则这条就永远看不到）')
    assert.equal(client.status().paused, true)

    client.resume()
    controller.enqueue(new TextEncoder().encode(panel(9)))
    const deadline = Date.now() + 2000
    while (messages.length === 0 && Date.now() < deadline) {
      await new Promise((resolve) => setTimeout(resolve, 10))
    }
    assert.equal(messages.length, 1)
    await waitFor(() => ackCalls === 1, 'guarded ACK')
  } finally {
    client.dispose()
    controller.close()
  }
})


test('renderPanel marks a source that is still active', () => {
  const text = renderPanel({
    inboxId: 'bma3',
    revision: 9,
    pushRevision: 4,
    totalItems: 1,
    items: [{
      id: 'itm-1', source: 'qq_group/bot-1/1', sourceLabel: 'QQ群 1',
      priority: 200, totalMessages: 3, omittedMessages: 0, continued: true,
      entries: [{ line: '[12:00] #1 A：hi' }],
    }],
  })
  assert.match(text, /push=4/)
  assert.match(text, /（消息更新活跃）/)
})

test('a persisted push revision prevents re-injection after a plugin restart', async () => {
  const stateFile = join(mkdtempSync(join(tmpdir(), 'bma3-inbox-')), 'state.json')
  const paths = inboxStatePaths({ stateFile })
  const panel = {
    inboxId: 'bma3', revision: 7, pushRevision: 5, inboxIdentity: 'inb_test_restart',
    totalItems: 1, includeOmittedCount: true,
    items: [{
      id: 'itm-1', frozenRevision: 5,
      source: 'qq_group/bot-1/1', sourceLabel: 'QQ群 1',
      priority: 300, totalMessages: 1, omittedMessages: 0, continued: false,
      entries: [{ line: '[12:00] #1 A：hi' }],
    }],
  }
  const run = async (messages, expectInjection = true) => {
    const agent = { id: 'session-1', status: 'idle', followup(message) { messages.push(message) } }
    const ctx = { agents: { get: () => agent, list: () => [agent] } }
    let controller
    let ackCalls = 0
    const body = new ReadableStream({ start(next) { controller = next } })
    const fetchImpl = async (url, init) => {
      if (url.endsWith('/events')) return { ok: true, status: 200, body }
      if (url.endsWith('/plugin/heartbeat')) {
        return { ok: true, status: 200, json: async () => ({ mcpStartId: 'mcp-1' }) }
      }
      if (url.endsWith('/ack')) {
        ackCalls += 1
        return completeAck(JSON.parse(init.body), { ackedRevision: 7 })
      }
      if (url.endsWith('/panel')) return emptyPanel('inb_test_restart', 5)
      throw new Error(`unexpected URL ${url}`)
    }
    const client = createInboxClient(ctx, {
      baseUrl: 'http://127.0.0.1:18766', inboxId: 'bma3', envFile: tokenEnvFile('secret'),
      fetchImpl, pumpMs: 10, heartbeatMs: 10000, stateFile,
    })
    client.start()
    const frame = 'id: 7\nevent: panel\ndata: ' + JSON.stringify(panel) + '\n\n'
    controller.enqueue(new TextEncoder().encode(frame))
    if (expectInjection) {
      await waitFor(() => messages.length === 1, 'first injection')
      await waitFor(() => ackCalls === 1 && client.status().pendingAck === null, 'first guarded ACK')
    } else {
      await new Promise((resolve) => setTimeout(resolve, 250))
    }
    return { client, controller, messages }
  }

  const first = await run([])
  assert.equal(first.messages.length, 1)
  first.client.dispose()
  first.controller.close()

  const second = await run([], false)
  assert.equal(second.messages.length, 0, '同一 pushRevision 重启后不能再注入')
  const saved = JSON.parse(readFileSync(paths.v2, 'utf8'))
  assert.equal(saved.pendingAck, null)
  assert.equal(saved.injectedPushRevision, 5)
  assert.equal(saved.lastPushRevision, 5)
  second.client.dispose()
  second.controller.close()
})

/**
 * Regression: shipping a new plugin version (or any hot reload) tore the row down, and the
 * teardown's `stop(false)` wrote the ENGINE flag `stopped: true` into the state file. On the
 * next load `createState` reads that as "the user stopped it", and `apply()` skips both
 * `restore()` and `start()` — so a reload silently disabled the inbox forever.
 *
 * Intent vs engine: `state.stopped` is the persisted USER INTENT; the closure `stopped` is the
 * runtime engine. Only the intent may be persisted.
 */
test('unloading the plugin must not persist the user-stop intent', async () => {
  const dir = mkdtempSync(join(tmpdir(), 'bma3-reload-'))
  const stateFile = join(dir, 'state.json')
  const paths = inboxStatePaths({ stateFile })
  const agent = { id: 'session-1', status: 'idle', followup() {} }
  const controllers = []
  const fetchImpl = async (url) => {
    if (url.endsWith('/events')) {
      let controller
      const body = new ReadableStream({ start(next) { controller = next } })
      controllers.push(controller)
      return { ok: true, status: 200, body }
    }
    if (url.endsWith('/plugin/heartbeat')) {
      return { ok: true, status: 200, json: async () => ({ mcpStartId: 'mcp-1' }) }
    }
    throw new Error(`unexpected URL ${url}`)
  }
  const config = {
    baseUrl: 'http://127.0.0.1:18777', inboxId: 'bma3', envFile: tokenEnvFile('secret'),
    fetchImpl, pumpMs: 10, heartbeatMs: 10000, stateFile,
  }
  const makeCtx = () => {
    const disposers = []
    return {
      agents: { get: () => agent, list: () => [agent] },
      effect: (callback) => { const disposer = callback(); disposers.push(disposer); return disposer },
      dispose: () => { for (const disposer of disposers.splice(0)) disposer?.() },
    }
  }

  const firstCtx = makeCtx()
  const first = apply(firstCtx, config)
  assert.equal(first.status().running, true)
  firstCtx.dispose()
  const afterUnload = JSON.parse(readFileSync(paths.v2, 'utf8'))
  assert.equal(afterUnload.stopped, false, '拆掉插件不等于用户点了 stop')

  const secondCtx = makeCtx()
  const second = apply(secondCtx, config)
  assert.equal(second.status().running, true, '重新加载后必须自己起来')

  // An explicit stop IS user intent and must survive a reload.
  second.stop()
  secondCtx.dispose()
  const afterStop = JSON.parse(readFileSync(paths.v2, 'utf8'))
  assert.equal(afterStop.stopped, true)

  const thirdCtx = makeCtx()
  const third = apply(thirdCtx, config)
  assert.equal(third.status().running, false, '用户显式 stop 过，重载后不该自己起来')
  thirdCtx.dispose()
  for (const controller of controllers) { try { controller.close() } catch { /* already closed */ } }
})

test('bind persists the session and mounts its recorded preset before resuming it', async () => {
  const stateFile = join(mkdtempSync(join(tmpdir(), 'bma3-bind-')), 'state.json')
  const paths = inboxStatePaths({ stateFile })
  let resumed = null
  let mounted = null
  const agentContext = {}
  const session = { header: { agentPreset: 'standard' } }
  const agent = { id: 'session-9', status: 'idle', session, followup() {} }
  const presets = {
    presetForSession(current) {
      assert.equal(current, session)
      return 'bma3'
    },
    async mount(context, presetId) {
      assert.equal(context, agentContext)
      mounted = presetId
    },
  }
  const ctx = {
    agents: {
      get: () => undefined,
      list: () => [],
      resume: async ({ resumeSessionId, setup }) => {
        await setup(agentContext, agent)
        resumed = resumeSessionId
        return { agent, dispose() {} }
      },
    },
    effect: (callback) => callback(),
    get: (key) => key === 'agentPresets' ? presets : undefined,
  }
  const fetchImpl = async (url) => {
    if (url.endsWith('/events')) {
      return { ok: true, status: 200, body: new ReadableStream({ start() {} }) }
    }
    if (url.endsWith('/plugin/heartbeat')) {
      return { ok: true, status: 200, json: async () => ({ mcpStartId: 'mcp-1' }) }
    }
    return { ok: true, status: 200, json: async () => ({ ackedRevision: 1 }) }
  }
  const client = createInboxClient(ctx, {
    baseUrl: 'http://127.0.0.1:18766', inboxId: 'bma3', envFile: tokenEnvFile('secret'),
    fetchImpl, pumpMs: 10, heartbeatMs: 10000, stateFile, autoStart: false,
  })
  client.bind('session-9')
  const deadline = Date.now() + 2000
  while (resumed === null && Date.now() < deadline) {
    await new Promise((resolve) => setTimeout(resolve, 10))
  }
  assert.equal(resumed, 'session-9')
  assert.equal(mounted, 'bma3')
  assert.equal(JSON.parse(readFileSync(paths.v2, 'utf8')).targetSessionId, 'session-9')
  client.dispose()
})

test('a bound target never falls back to another idle session', () => {
  const other = { id: 'session-other', status: 'idle' }
  const stateFile = join(mkdtempSync(join(tmpdir(), 'bma3-bound-')), 'state.json')
  const client = createInboxClient(
    { agents: { get: () => undefined, list: () => [other] } },
    {
      baseUrl: 'http://127.0.0.1:18766', inboxId: 'bma3', envFile: tokenEnvFile('secret'),
      fetchImpl: async () => ({ ok: true, status: 200, json: async () => ({}) }),
      persistState: false, autoStart: false, stateFile,
    })
  client.bind('session-missing')
  assert.equal(client.status().agentLive, false)
  client.stop(false)
})

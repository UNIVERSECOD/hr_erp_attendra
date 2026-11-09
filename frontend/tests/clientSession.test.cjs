const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vm = require('node:vm')

function setup(newUserId = 1) {
  let refreshes = 0
  const state = { user: { id: 1 }, csrfToken: 'old-csrf',
    restore: async () => { refreshes++; state.user = { id: newUserId }; state.csrfToken = 'new-csrf' },
    clearSession: () => { state.user = null } }
  const source = fs.readFileSync(require('node:path').join(__dirname, '../src/api/client.ts'), 'utf8')
    .replace('import.meta.env.VITE_API_URL', "''")
  const exports = {}, location = { href: '' }
  vm.runInNewContext(ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020, esModuleInterop: true } }).outputText,
    { exports, require: id => id.includes('authStore') ? { useAuthStore: { getState: () => state } } : require(id), window: { location }, FormData })
  return { client: exports.default, location, refreshes: () => refreshes }
}
const csrfFailure = config => Promise.reject({ config, response: { status: 403, data: { code: 'SESSION_CSRF_INVALID' } } })
test('same-account cookie rotation refreshes CSRF and retries the rejected operation once', async () => {
  const { client, refreshes } = setup()
  let requests = 0
  client.defaults.adapter = async config => {
    requests++
    if (requests === 1) return csrfFailure(config)
    assert.equal(config.headers['X-CSRF-Token'], 'new-csrf')
    assert.equal(config.data, '{"name":"unchanged"}')
    return { status: 200, data: 'ok', headers: {}, config }
  }
  await client.post('/branches', { name: 'unchanged' })
  assert.equal(requests, 2); assert.equal(refreshes(), 1)
})
test('an account switch in another tab never replays a write under the new account', async () => {
  const { client, location } = setup(2)
  let requests = 0
  client.defaults.adapter = config => { requests++; return csrfFailure(config) }
  await assert.rejects(client.post('/branches', { name: 'old account intent' }))
  assert.equal(requests, 1); assert.equal(location.href, '/')
})
test('permission denials and persistent CSRF failures cannot cause a retry loop', async () => {
  for (const code of ['FORBIDDEN', 'SESSION_CSRF_INVALID']) {
    const { client } = setup()
    let requests = 0
    client.defaults.adapter = config => { requests++; return Promise.reject({ config, response: { status: 403, data: { code } } }) }
    await assert.rejects(client.post('/devices', {}))
    assert.equal(requests, code === 'FORBIDDEN' ? 1 : 2)
  }
})

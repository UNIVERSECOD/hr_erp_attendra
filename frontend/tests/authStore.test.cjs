const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vm = require('node:vm')
function store(fetch, localStorage = { removeItem() {} }) {
  const source = fs.readFileSync(require('node:path').join(__dirname, '../src/store/authStore.ts'), 'utf8')
    .replace('import.meta.env.VITE_API_URL', "''")
  const exports = {}
  vm.runInNewContext(ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText,
    { exports, require, fetch, localStorage })
  return exports.useAuthStore
}
const session = { user: { id: 1 }, csrfToken: 'test-csrf', expiresAt: Date.now() + 60000 }
test('browser storage restrictions do not prevent the login screen from loading', () => {
  assert.doesNotThrow(() => store(async () => ({}), { removeItem() { throw new Error('Storage disabled') } }))
})

test('logout recovers a CSRF token changed by another tab of the same account', async () => {
  const state = store(async (url, options) => {
    if (url.endsWith('/logout')) return options.headers['X-CSRF-Token'] === 'fresh-csrf'
      ? { ok: true } : { ok: false, status: 403, json: async () => ({ code: 'SESSION_CSRF_INVALID' }) }
    return { ok: true, json: async () => ({ ...session, csrfToken: 'fresh-csrf' }) }
  })
  state.getState().setAuth(session)
  await state.getState().logout()
  assert.equal(state.getState().isAuthenticated, false)
})

test('logout never retries against a different account opened in another tab', async () => {
  let logoutCalls = 0
  const state = store(async (url) => {
    if (url.endsWith('/logout')) {
      logoutCalls++
      return { ok: false, status: 403, json: async () => ({ code: 'SESSION_CSRF_INVALID' }) }
    }
    return { ok: true, json: async () => ({ ...session, user: { id: 2 } }) }
  })
  state.getState().setAuth(session)
  await assert.rejects(state.getState().logout(), /Hesab başqa vərəqdə dəyişib/)
  assert.equal(logoutCalls, 1)
  assert.equal(state.getState().isAuthenticated, false)
})
test('restores a cookie session after a reload without persistent bearer credentials', async () => {
  const state = store(async (_url, options) => {
    assert.equal(options.credentials, 'include')
    return { ok: true, json: async () => session }
  })
  await state.getState().restore()
  assert.equal(state.getState().isAuthenticated, true)
  assert.equal(state.getState().initialized, true)
})
test('logout awaits server revocation and sends the CSRF value', async () => {
  let complete
  const state = store((_url, options) => {
    assert.equal(options.headers['X-CSRF-Token'], session.csrfToken)
    return new Promise(resolve => { complete = resolve })
  })
  state.getState().setAuth(session)
  const pending = state.getState().logout()
  assert.equal(state.getState().isAuthenticated, true)
  complete({ ok: true })
  await pending
  assert.equal(state.getState().isAuthenticated, false)
})
test('failed logout does not falsely claim that the server session ended', async () => {
  const state = store(async () => ({ ok: false, status: 500 }))
  state.getState().setAuth(session)
  await assert.rejects(state.getState().logout())
  assert.equal(state.getState().isAuthenticated, true)
})

const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vm = require('node:vm')
function store(fetch) {
  const source = fs.readFileSync(require('node:path').join(__dirname, '../src/store/authStore.ts'), 'utf8')
    .replace('import.meta.env.VITE_API_URL', "''")
  const exports = {}
  vm.runInNewContext(ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText,
    { exports, require, fetch, localStorage: { removeItem() {} } })
  return exports.useAuthStore
}
const session = { user: { id: 1 }, csrfToken: 'test-csrf', expiresAt: Date.now() + 60000 }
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

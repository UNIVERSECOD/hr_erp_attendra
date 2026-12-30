const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')

const source = fs.readFileSync(path.join(__dirname, '../src/utils/faceImage.ts'), 'utf8')
const compiled = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } })
const api = {}
vm.runInNewContext(compiled.outputText, { exports: api })

test('photo operations target the exact terminal number and preserve leading zeroes', () => {
  assert.equal(api.terminalEmployeeMatches('0017', '17', '0017'), true)
  assert.equal(api.terminalEmployeeMatches('0017', '17', '17'), false)
  assert.equal(api.terminalEmployeeMatches(undefined, 'HR17', 'HR17'), true)
  assert.equal(api.terminalEmployeeMatches(undefined, 'HR17', 'hr17'), false)
  assert.equal(api.terminalEmployeeMatches(undefined, undefined, ''), false)
})

test('photo feedback distinguishes confirmed delivery, partial delivery and no assignments', () => {
  const result = { totalDevices: 2, facesSynced: 2, failedDevices: 0, errors: [] }
  assert.equal(api.faceSyncWarning(result), null)
  const warning = api.faceSyncWarning({ ...result, facesSynced: 1, failedDevices: 1, errors: ['Terminal cavab vermədi.'] })
  assert.match(warning, /1\/2/)
  assert.match(warning, /Terminal cavab vermədi/)
  assert.match(api.faceSyncWarning({ ...result, totalDevices: 0, facesSynced: 0 }), /terminal təyin edilməyib/)
})

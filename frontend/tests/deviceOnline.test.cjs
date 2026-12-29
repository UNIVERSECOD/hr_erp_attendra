const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')

test('online state and elapsed time interpret a timezone-free timestamp in Baku', () => {
  const exports = {}
  const source = fs.readFileSync(path.join(__dirname, '../src/utils/deviceOnline.ts'), 'utf8')
  class Clock extends Date {
    static now() { return Date.parse('2026-10-20T08:01:00Z') }
  }
  vm.runInNewContext(ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS },
  }).outputText, { exports, Date: Clock })
  for (const stamp of ['2026-10-20T12:00:00', '2026-10-20T08:00:00Z', '2026-10-20T12:00:00+04:00']) {
    assert.equal(exports.isDeviceOnline('ACTIVE', stamp, true), true)
    assert.equal(exports.relativeTime(stamp), '1 dəq əvvəl')
    assert.equal(exports.isDeviceOnline('ACTIVE', stamp, false), false)
  }
  assert.equal(exports.isDeviceOnline('ACTIVE', '2026-10-20T11:49:00', true), false)
})

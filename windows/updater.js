// Downloads newer page files, checks every one, and only then makes them current.
const fs = require('fs'), path = require('path'), crypto = require('crypto')
const SHELL = 1, sha = (b) => crypto.createHash('sha256').update(b).digest('hex'), num = (t) => parseInt(String(t).split('\n')[0], 10) || 0
module.exports = (dir, bundled, base, fetch) => {
  const read = (n) => { try { return num(fs.readFileSync(path.join(dir, n), 'utf8')) } catch { return 0 } }
  const write = (n, v) => { fs.writeFileSync(path.join(dir, n + '.new'), String(v)); fs.renameSync(path.join(dir, n + '.new'), path.join(dir, n)) }
  const own = num(fs.readFileSync(path.join(bundled, 'version.txt'), 'utf8'))
  const current = () => { const v = read('current'), f = path.join(dir, 'v' + v); return v > own && fs.existsSync(f) ? f : null }
  const have = () => current() ? read('current') : own
  const get = async (n) => { const r = await fetch(base + n + '?t=' + Date.now(), { cache: 'no-store', signal: AbortSignal.timeout(60000) }); if (!r.ok) throw Error('HTTP ' + r.status); return Buffer.from(await r.arrayBuffer()) }
  return { current, have, reject: () => { const v = have(); if (v > own) { write('bad', v); write('current', 0) } },
    async check(force) {
      if (force) fs.rmSync(path.join(dir, 'bad'), { force: true })
      const list = (await get('version.txt')).toString(), v = num(list), L = list.split('\n')
      if (v <= have() || v === read('bad')) return 'none'
      if (+L[1].trim().split(' ')[1] > SHELL) return 'install'
      const tmp = path.join(dir, 'tmp'), old = current(), next = path.join(dir, 'v' + v); fs.rmSync(tmp, { recursive: true, force: true }); fs.mkdirSync(tmp, { recursive: true })
      for (const l of L.slice(2)) { if (!l.trim()) continue
        const want = l.slice(0, 64), n = l.slice(64).trim(); if (!/^[\w-]+(\.[\w-]+)*(\/[\w-]+(\.[\w-]+)*)?$/.test(n)) throw Error('name ' + n)
        let b = null; for (const d of [old, bundled]) if (d && !b) try { const x = fs.readFileSync(path.join(d, n)); if (sha(x) === want) b = x } catch {}
        b = b || await get(n); if (sha(b) !== want) throw Error('checksum ' + n)
        fs.mkdirSync(path.dirname(path.join(tmp, n)), { recursive: true }); fs.writeFileSync(path.join(tmp, n), b) }
      fs.writeFileSync(path.join(tmp, 'version.txt'), list); fs.rmSync(next, { recursive: true, force: true }); fs.renameSync(tmp, next); write('current', v)
      for (const f of fs.readdirSync(dir)) if (/^v\d+$/.test(f) && path.join(dir, f) !== next && path.join(dir, f) !== old) fs.rmSync(path.join(dir, f), { recursive: true, force: true })
      return 'ready' } }
}

// My checklists for Windows: shows the bundled page, which syncs through Firebase.
const { app, BrowserWindow, Menu, protocol, shell, session, ipcMain, nativeTheme, net } = require('electron')
const fs = require('fs'), path = require('path')
const ROOT = path.join(__dirname, 'www'), HOME = 'app://checklists/index.html'
const TYPE = { '.html': 'text/html', '.js': 'text/javascript', '.json': 'application/json', '.txt': 'text/plain' }
app.setAppUserModelId('ca.jon.checklists')
if (process.env.CL_DATA) app.setPath('userData', process.env.CL_DATA)
protocol.registerSchemesAsPrivileged([{ scheme: 'app', privileges: { standard: true, secure: true, supportFetchAPI: true } }])
const cfg = () => path.join(app.getPath('userData'), 'window.json')
let win, up, root = null, shown = 0, pending = false, last = 0
const UPDATES = process.env.CL_UPDATES || 'https://raw.githubusercontent.com/jininjin/my-checklists/main/www/'
const run = (js) => win && !win.isDestroyed() ? win.webContents.executeJavaScript(js).catch(() => null) : null
async function checkForUpdate() {
  if (pending || Date.now() - last < 15 * 60e3) return
  last = Date.now()
  try { const r = await up.check(); if (r === 'ready') { pending = true; run('window.updateReady&&updateReady()') } else if (r === 'install') run('window.needsInstall&&needsInstall()') } catch (e) { console.log('update check:', e.message) }
}
ipcMain.on('update', async () => { let s, why = ''; try { const r = await up.check(true); s = r === 'install' ? 'install' : up.have() > shown ? 'ready' : 'none' } catch (e) { s = 'error'; why = e.message } run(`window.updateResult&&updateResult(${JSON.stringify(s)},${JSON.stringify(why)})`) })
ipcMain.on('look', (e, c, light) => { if (!/^#[0-9a-f]{6}$/i.test(c) || !win) return; nativeTheme.themeSource = light ? 'light' : 'dark'; win.setBackgroundColor(c) })
function open() {
  let b = { width: 1100, height: 820 }; try { b = JSON.parse(fs.readFileSync(cfg(), 'utf8')) } catch {}
  win = new BrowserWindow({ ...b, minWidth: 380, minHeight: 500, title: 'My checklists', icon: path.join(__dirname, 'assets/icon.png'), backgroundColor: '#111315', autoHideMenuBar: true, webPreferences: { preload: path.join(__dirname, 'preload.js'), sandbox: true, contextIsolation: true, spellcheck: true } })
  win.on('close', () => { try { fs.writeFileSync(cfg(), JSON.stringify(win.getNormalBounds())) } catch {} })
  const out = (u) => { if (/^https?:/i.test(u)) shell.openExternal(u) }
  win.webContents.setWindowOpenHandler(({ url }) => { out(url); return { action: 'deny' } })
  win.webContents.on('will-navigate', (e, u) => { if (!u.startsWith('app://checklists/')) { e.preventDefault(); out(u) } })
  win.on('focus', checkForUpdate)
  // Switching away is a good moment to move to a downloaded update.
  win.on('blur', async () => { if (pending && await run('!!(window.canReload&&canReload())') && pending) win.loadURL(HOME) })
  win.webContents.on('did-finish-load', () => { checkForUpdate(); if (root) setTimeout(async () => { if (root && await run('window.APP_OK===true') !== true) { up.reject(); if (win && !win.isDestroyed()) win.loadURL(HOME) } }, 8000) })
  win.loadURL(HOME)
}
if (!app.requestSingleInstanceLock()) app.quit()
else {
  app.on('second-instance', () => { if (win) { if (win.isMinimized()) win.restore(); win.focus() } })
  app.on('window-all-closed', () => app.quit())
  app.whenReady().then(() => {
    up = require('./updater')(path.join(app.getPath('userData'), 'www'), ROOT, UPDATES, net.fetch)
    setInterval(() => { last = 0; checkForUpdate() }, 60 * 60e3)
    protocol.handle('app', async (req) => {
      const name = decodeURIComponent(new URL(req.url).pathname).slice(1) || 'index.html'
      // A page always runs with one complete set of files: switch only when it loads.
      if (name === 'index.html') { root = up.current(); shown = up.have(); pending = false }
      for (const base of [root, ROOT]) {
        if (!base) continue
        const f = path.normalize(path.join(base, name))
        if (!f.startsWith(base + path.sep)) break
        try { return new Response(await fs.promises.readFile(f), { headers: { 'cache-control': 'no-store', 'content-type': (TYPE[path.extname(f)] || 'application/octet-stream') + '; charset=utf-8' } }) } catch {}
      }
      return new Response('', { status: 404 })
    })
    session.defaultSession.setPermissionRequestHandler((_w, p, cb) => cb(p === 'clipboard-sanitized-write'))
    Menu.setApplicationMenu(Menu.buildFromTemplate([{ role: 'editMenu' }, { label: 'View', submenu: [{ role: 'reload' }, { role: 'zoomIn' }, { role: 'zoomOut' }, { role: 'resetZoom' }, { role: 'togglefullscreen' }] }]))
    open()
  })
}

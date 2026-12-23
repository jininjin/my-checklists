// My checklists for Windows: shows the bundled page, which syncs through Firebase.
const { app, BrowserWindow, Menu, protocol, shell, session, ipcMain, nativeTheme, net, Tray, Notification } = require('electron')
const fs = require('fs'), path = require('path')
const ROOT = path.join(__dirname, 'www'), HOME = 'app://checklists/index.html'
const TYPE = { '.html': 'text/html', '.js': 'text/javascript', '.json': 'application/json', '.txt': 'text/plain' }
app.setAppUserModelId('ca.jon.checklists')
if (process.env.CL_DATA) app.setPath('userData', process.env.CL_DATA)
protocol.registerSchemesAsPrivileged([{ scheme: 'app', privileges: { standard: true, secure: true, supportFetchAPI: true } }])
const cfg = () => path.join(app.getPath('userData'), 'window.json')
let win, tray, quitting = false, since = Date.now(), up, root = null, shown = 0, pending = false, last = 0
const UPDATES = process.env.CL_UPDATES || 'https://raw.githubusercontent.com/jininjin/my-checklists/main/www/'
const run = (js) => win && !win.isDestroyed() ? win.webContents.executeJavaScript(js).catch(() => null) : null
async function checkForUpdate() {
  if (pending || Date.now() - last < 15 * 60e3) return
  last = Date.now()
  try { const r = await up.check(); if (r === 'ready') { pending = true; run('window.updateReady&&updateReady()') } else if (r === 'install') run('window.needsInstall&&needsInstall()') } catch (e) { console.log('update check:', e.message) }
}
ipcMain.on('update', async () => { let s, why = ''; try { const r = await up.check(true); s = r === 'install' ? 'install' : up.have() > shown ? 'ready' : 'none' } catch (e) { s = 'error'; why = e.message } run(`window.updateResult&&updateResult(${JSON.stringify(s)},${JSON.stringify(why)})`) })
ipcMain.on('look', (e, c, light) => { if (!/^#[0-9a-f]{6}$/i.test(c) || !win) return; nativeTheme.themeSource = light ? 'light' : 'dark'; win.setBackgroundColor(c) })
// Reminders: the page hands over every dated task, and keeps syncing while the window is hidden.
const tasksFile = () => path.join(app.getPath('userData'), 'tasks.json')
let tasks = []
const live = new Set()
const when = (x) => { const [y, m, d] = String(x.due).split('-').map(Number), [h, n] = String(x.at).split(':').map(Number); return x.at ? +new Date(y, m - 1, d, h, n) : 0 }
const show = () => { if (!win || win.isDestroyed()) open(); if (win.isMinimized()) win.restore(); win.show(); win.focus() }
ipcMain.on('data', (e, j) => { try { const a = JSON.parse(j); if (Array.isArray(a)) { tasks = a; fs.writeFileSync(tasksFile(), j) } } catch (e) { console.log('tasks:', e.message) } })
function ring() {
  const now = Date.now(), from = Math.max(since, now - 864e5); since = now
  for (const x of tasks) {
    const t = when(x); if (!(t > from && t <= now)) continue
    const n = new Notification({ title: String(x.t), body: 'Due now' + (x.ln ? ' · ' + x.ln : ''), icon: path.join(__dirname, 'assets/icon.png') })
    live.add(n)
    n.on('click', () => { live.delete(n); show(); run(`window.openTask&&openTask(${JSON.stringify(x.l)},${JSON.stringify(x.i)})`) })
    n.on('close', () => live.delete(n)); n.show(); if (process.env.CL_TEST) console.log('RING', x.t)
  }
}
function menu() {
  const login = process.platform === 'win32' && app.getLoginItemSettings({ args: ['--hidden'] }).openAtLogin
  tray.setContextMenu(Menu.buildFromTemplate([{ label: 'Open My checklists', click: show }, { label: 'Calendar', click: () => { show(); run('window.openCalendar&&openCalendar()') } }, { type: 'separator' },
    { label: 'Start with Windows', type: 'checkbox', checked: login, click: (i) => { app.setLoginItemSettings({ openAtLogin: i.checked, args: ['--hidden'] }); menu() } }, { type: 'separator' }, { label: 'Quit', click: () => { quitting = true; app.quit() } }]))
}
function open() {
  let b = { width: 1100, height: 820 }; try { b = JSON.parse(fs.readFileSync(cfg(), 'utf8')) } catch {}
  win = new BrowserWindow({ ...b, minWidth: 380, minHeight: 500, title: 'My checklists', icon: path.join(__dirname, 'assets/icon.png'), backgroundColor: '#111315', autoHideMenuBar: true, webPreferences: { preload: path.join(__dirname, 'preload.js'), sandbox: true, contextIsolation: true, spellcheck: true, backgroundThrottling: false }, show: !process.argv.includes('--hidden') })
  win.on('close', (e) => {
    try { fs.writeFileSync(cfg(), JSON.stringify(win.getNormalBounds())) } catch {}
    // Closing the window keeps the app by the clock, so reminders still ring.
    if (quitting || !tray) return
    e.preventDefault(); win.hide()
    const f = path.join(app.getPath('userData'), 'told'); if (!fs.existsSync(f)) { fs.writeFileSync(f, '1'); new Notification({ title: 'My checklists is still running', body: 'It stays by the clock so reminders can ring. Right-click its icon there to quit.' }).show() }
  })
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
  app.on('second-instance', show)
  app.on('before-quit', () => { quitting = true })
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
    try { tasks = JSON.parse(fs.readFileSync(tasksFile(), 'utf8')) } catch {}
    // Windows shows an app's notifications only if its Start menu shortcut carries the app's id.
    if (process.platform === 'win32' && app.isPackaged) try { shell.writeShortcutLink(path.join(app.getPath('appData'), 'Microsoft/Windows/Start Menu/Programs/My checklists.lnk'), 'create', { target: process.execPath, appUserModelId: 'ca.jon.checklists', description: 'My checklists' }) } catch {}
    try { tray = new Tray(path.join(__dirname, 'assets', process.platform === 'win32' ? 'icon.ico' : 'icon.png')); tray.setToolTip('My checklists'); tray.on('click', show); menu() } catch (e) { console.log('tray:', e.message) }
    open(); setInterval(ring, process.env.CL_TEST ? 1000 : 15000)
  })
}

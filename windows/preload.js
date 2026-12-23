const { contextBridge, ipcRenderer } = require('electron')
contextBridge.exposeInMainWorld('Shell', { look: (c, light) => ipcRenderer.send('look', String(c), light === true), update: () => ipcRenderer.send('update'), data: (j) => ipcRenderer.send('data', String(j)) })

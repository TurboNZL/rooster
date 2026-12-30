const { contextBridge, ipcRenderer: ipc } = require('electron');
if (location.protocol === 'file:') contextBridge.exposeInMainWorld('setup', { connect: url => ipc.invoke('connect', url) });
else contextBridge.exposeInMainWorld('rooster', { show: (k, url, b) => ipc.send('show', k, url, b), hide: () => ipc.send('hide'), cover: on => ipc.send('cover', on), open: (k, url) => ipc.send('open', k, url), pc: what => ipc.invoke('pc', what), local: () => ipc.invoke('local'), nav: (k, what) => ipc.send('nav', k, what), forget: () => ipc.send('forget'), onLink: f => ipc.on('link', (e, u) => f(u)) });

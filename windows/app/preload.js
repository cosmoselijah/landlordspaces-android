'use strict';
// The only thing the website can ask the app for: show a Windows alert. Nothing else is exposed.
const { contextBridge, ipcRenderer } = require('electron');
if (window === window.top) contextBridge.exposeInMainWorld('lsDesktop', {
  alert: a => ipcRenderer.send('ls-alert', { title: String((a && a.title) || '').slice(0, 120), body: String((a && a.body) || '').slice(0, 300), url: String((a && a.url) || '').slice(0, 500) }),
});

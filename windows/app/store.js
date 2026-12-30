'use strict';
// True in the copy that comes from the Microsoft Store. Windows updates that copy, so it never downloads an installer itself.
const { shell } = require('electron');
const on = process.windowsStore === true;
const openUpdates = () => shell.openExternal('ms-windows-store://downloadsandupdates').catch(() => {});
module.exports = { on, openUpdates };

import { contextBridge, ipcRenderer } from "electron";

contextBridge.exposeInMainWorld("museDesktop", {
  platform: process.platform,
  toggleAlwaysOnTop: () => ipcRenderer.invoke("muse:toggle-pin"),
  minimizeToTray: () => ipcRenderer.send("muse:hide"),
});

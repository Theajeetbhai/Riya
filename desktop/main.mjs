import { app, BrowserWindow, globalShortcut, ipcMain, Menu, Tray, nativeImage } from "electron";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const WEB_INDEX = app.isPackaged
  ? path.join(__dirname, "web", "index.html")
  : path.resolve(__dirname, "..", "web", "index.html");

let mainWindow = null;
let tray = null;

function createWindow() {
  mainWindow = new BrowserWindow({
    width: 460,
    height: 760,
    minWidth: 360,
    minHeight: 560,
    backgroundColor: "#070914",
    title: "MUSE AI",
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, "preload.mjs"),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
    },
  });

  mainWindow.loadFile(WEB_INDEX);

  mainWindow.on("close", (event) => {
    if (!app.isQuitting) {
      event.preventDefault();
      mainWindow.hide();
    }
  });
}

function toggleWindow() {
  if (!mainWindow) {
    createWindow();
    return;
  }
  if (mainWindow.isVisible()) {
    mainWindow.hide();
  } else {
    mainWindow.show();
    mainWindow.focus();
  }
}

app.whenReady().then(() => {
  createWindow();

  // Global hotkey to summon MUSE AI from any desktop app
  globalShortcut.register("CommandOrControl+Shift+Space", toggleWindow);

  // Minimal tray icon (16x16 empty fallback image; replace with icon.png for custom branding)
  const icon = nativeImage.createEmpty();
  tray = new Tray(icon);
  tray.setToolTip("MUSE AI Assistant (Ctrl+Shift+Space)");
  tray.setContextMenu(
    Menu.buildFromTemplate([
      { label: "Open / Hide MUSE AI", click: toggleWindow },
      {
        label: "Always On Top",
        type: "checkbox",
        checked: false,
        click: (item) => mainWindow?.setAlwaysOnTop(item.checked),
      },
      { type: "separator" },
      {
        label: "Quit",
        click: () => {
          app.isQuitting = true;
          app.quit();
        },
      },
    ])
  );
  tray.on("click", toggleWindow);

  ipcMain.handle("muse:toggle-pin", () => {
    if (!mainWindow) return false;
    const next = !mainWindow.isAlwaysOnTop();
    mainWindow.setAlwaysOnTop(next);
    return next;
  });

  ipcMain.on("muse:hide", () => mainWindow?.hide());

  app.on("activate", () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
    else mainWindow?.show();
  });
});

app.on("will-quit", () => {
  globalShortcut.unregisterAll();
});

app.on("window-all-closed", () => {
  if (process.platform !== "darwin") app.quit();
});

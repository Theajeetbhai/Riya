# MUSE AI Desktop App

Lightweight cross-platform desktop companion (**Windows, macOS, Linux**) built with Electron, loading the shared [../web/index.html](../web/index.html) interface.

## Features
- Global hotkey **`Ctrl+Shift+Space`** (`Cmd+Shift+Space` on macOS) to show/hide Muse AI from any app
- System tray background presence & Always-On-Top toggle
- Shares the exact same `backend/` Gemini server (`http://127.0.0.1:8787` or your Render/Railway HTTPS URL)
- Voice input/output + streaming chat + Dark/Light themes

## Run on Desktop (Windows / macOS / Linux)

1. Start the backend (`../backend`):
   ```bash
   cd ../backend
   pnpm start
   ```
2. Install Electron and launch the desktop app:
   ```bash
   cd ../desktop
   pnpm install
   pnpm start
   ```

*(Note: Electron GUI requires a desktop OS display; it has been scaffolded here and syntax-checked, not launched inside Termux.)*

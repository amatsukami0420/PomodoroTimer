# PomodoroTimer

Dependency‑free Pomodoro timer with a built‑in Web UI. Runs a tiny HTTP server and serves `src/web` (HTML/CSS/JS). Optionally opens a Spotify playlist or custom song links during breaks and can send media Play/Pause/Stop keys to your system.

## Overview
Features
- Focus/Break cycles with mm:ss countdown.
- Audible alarm on phase changes (uses `javax.sound.sampled`; falls back to `Toolkit.beep`).
- Web UI with live status, start/stop controls, optional music playlist/queue.
- Optional auto media control via system media keys (best‑effort).

Tech stack
- Language: Java (Java SE 8+)
- Frameworks/Libraries: `com.sun.net.httpserver` (built‑in), AWT/Desktop, `javax.sound.sampled`
- Frontend: vanilla HTML, CSS, and JavaScript served from `src/web`
- Package/build tool: none (compile and run with `javac`/`java`)

## Consolidation notes
This repository has been streamlined to a single application (Web UI). Changes included:
- Removed the old CLI app (`src/Timer.java`) to avoid duplicate logic and drift.
- Simplified static asset loading to a single canonical path: `src/web` (+ classpath fallback).
- Added a Stop API (`/api/stop`) and simplified media key handling using virtual‑key codes (0xB2 STOP, 0xB3 PLAY/PAUSE).
- Tightened and clarified the backend logic; added a single `DEBUG` toggle (off by default).
- Cleaned residual files and added a robust `.gitignore`.

## Requirements
- Java 8 or newer (JDK) installed and on PATH (`javac` and `java`)
- Windows PowerShell or Command Prompt for the commands below (macOS/Linux work similarly)

## Project structure
- `src/WebPomodoro.java` — Embedded web server + Web UI API and logic (port 8088 by default)
- `src/web/index.html`, `styles.css`, `app.js` — Static assets served by WebPomodoro
- `test_api.ps1` — Optional PowerShell helper to poke the API

## Setup and run (Web UI)
1) Compile
   `javac -cp src src\WebPomodoro.java`
2) Start the server
   `java -cp src WebPomodoro`
   - Opens `http://localhost:8088/` by default (browser should open automatically; if not, open manually)
3) Use the app
   - Set Focus and Break minutes, then click Start
   - Optional: paste a Spotify playlist URL and click Save
   - Or add individual song links (Spotify, YouTube, etc.) to the queue
   - Optional: enable "Auto control music" to send system media keys
   - Optional: enable "Open in Spotify app" to prefer the desktop app via `spotify:` URIs
   - Click Stop to halt the timer

macOS/Linux notes
- Replace backslashes with forward slashes in paths. Example:
  `javac -cp src src/WebPomodoro.java`
  `java -cp src WebPomodoro`

## Configuration and environment variables
- Environment variables: none required.
- Web GUI configuration: via on‑page controls; the server port is hardcoded to `8088`.
  - To change the port, edit the port variable in `WebPomodoro.main` (search for `int port = 8088;`) and recompile.

## Tests
- There are currently no automated tests in this repository.

## Troubleshooting
- "javac/java not found": Ensure Java is installed and added to PATH. Check: `java -version` and `javac -version`
- Port 8088 already in use: Close the app using it or change the port in `WebPomodoro.java` and recompile
- No sound: Some environments restrict audio devices; the app falls back to `Toolkit.beep`. Ensure system sound is enabled
- Browser didn’t open automatically: Manually open `http://localhost:8088/`
- Auto media control not working: Ensure your browser/player is allowed to respond to media keys on your OS

## License
No standard license file is present.
// TODO: Add a standard open‑source license (e.g., MIT/Apache‑2.0) or clarify custom terms in a LICENSE file

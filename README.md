# CHIEF Orb UI

A holographic orb voice assistant built with **Next.js** and **Three.js**. Talk
to it (or type), and it answers out loud using a **local Ollama model** - no
cloud AI, no API key.

Based on the open-source ULTRON orb interface by Sagar Tamang
([write-up](https://sagartamang.com/projects/ultron)), MIT licensed.

## Quick start

1. Install [Ollama](https://ollama.com) and pull a small, fast model:
   ```bash
   ollama pull llama3.2:3b
   ```
2. Install and configure the app:
   ```bash
   npm install
   cp .env.example .env.local     # Windows: copy .env.example .env.local
   ```
3. Run it. For the smoothest result use the production build (dev mode is slower):
   ```bash
   npm run build
   npm start
   ```
   Open <http://localhost:3000>, tap **TAP TO SPEAK** (or press `M`), and talk.

`.env.local` lets you change `OLLAMA_URL` and `OLLAMA_MODEL`. Local Ollama needs
no API key; `OLLAMA_API_KEY` is only for endpoints that require one.

## How it stays fast

- **Streaming.** Tokens stream from Ollama and each sentence is spoken the
  moment it is complete, instead of waiting for the whole answer.
- **Warm model.** The model is loaded when you turn the mic on and kept in
  memory for 30 minutes, so the first answer is not slow.
- **Short answers.** The system prompt asks for one or two sentences and the
  reply length is capped.
- **Instant commands.** "zoom in", "zoom out" and "reset" are handled locally and
  never wait on the model.
- **No self-listening.** The mic pauses while CHIEF speaks.
- **Lighter scene.** Shared textures and materials, fewer sprites, a capped
  pixel ratio, and a reduced-detail mode on phones and low-core devices. The
  film-grain and scanline overlays were removed.

## Controls

| Input | Action |
| --- | --- |
| Drag | Spin the orb |
| Pinch / scroll | Zoom |
| `M` / mic button | Start or stop listening |
| Text box | Type to CHIEF (works with no mic) |
| `R`, `+`, `-` | Reset view, zoom in, zoom out |

Say "zoom in", "zoom out" or "reset" to drive the orb by voice.

## Offline use

- The orb, the app shell (installable PWA), the model and the replies all run on
  your own machine, so none of that needs the internet.
- **Speech recognition is the exception.** Chrome's built-in recognizer uses a
  cloud service. With no internet, use the text box. Fully offline voice input
  would need a local speech-to-text engine (e.g. Whisper), which is not included.

## Using it on a phone

Run the app on your PC and open `http://<PC-LAN-IP>:3000` on the phone. Ollama
stays on the PC (the app server talks to it, the phone never does).

Browsers only allow the microphone on HTTPS or localhost, so on a phone over
plain HTTP, use the text box, or put the app behind an HTTPS tunnel (e.g.
ngrok) to use voice.

## Known issues

- Built and type-checked, and the Ollama connection was tested against a mock
  server, but it has **not been tested on a real phone** or with real Ollama
  models by the author of these changes. Expect rough edges.
- Voice input works best in Chrome. Firefox has no speech recognition, and Safari
  on iOS is inconsistent. Use the text box there.
- Speech recognition needs internet (see Offline use).
- Speech output uses the browser's default voice, which differs per device.
- The orb does not animate in response to your voice yet.
- Reduced-detail mode is chosen by a simple check (touch screen, small screen or
  4 or fewer CPU cores). Some devices may be picked wrongly.
- Page zoom is disabled so the orb can handle pinch zoom (an accessibility
  trade-off).
- App icons are simple generated ones.
- Hand-gesture/webcam control from the original project was removed.
- Some internal names (e.g. `JarvisOrb`) still come from the original project.

## Project layout

- `app/api/chat/route.ts` - streaming proxy to Ollama
- `components/JarvisOrb.tsx` - HUD and the listen/think/speak loop
- `lib/orbScene.ts` - the Three.js scene
- `lib/voiceControl.ts` - speech recognition and speech output
- `lib/ollama.ts` - streaming client and sentence splitter
- `lib/commands.ts` - instant local voice commands
- `public/` - PWA manifest, icons, service worker

## License

MIT. The original copyright notice is kept in `LICENSE`.

/**
 * Thin wrapper around the browser Web Speech API.
 *
 * - `VoiceListener`: speech-to-text. One utterance at a time; it can be
 *   paused while the assistant talks so the mic never hears the speaker.
 * - `Speaker`: text-to-speech with a queue, so sentences can be spoken the
 *   moment they stream in from the model.
 *
 * Note: in Chrome, speech *recognition* is done by a cloud service, so it
 * needs an internet connection. Speech *output* is local.
 */

export type ListenerStatus = "idle" | "listening" | "error";

export interface VoiceListenerCallbacks {
  /** Interim text while the user is still speaking. */
  onInterim: (text: string) => void;
  /** A finished utterance. */
  onFinal: (text: string) => void;
  onStatus: (status: ListenerStatus) => void;
  onError: (message: string) => void;
}

interface SpeechRecognitionResultLike {
  isFinal: boolean;
  0: { transcript: string };
}
interface SpeechRecognitionEventLike extends Event {
  resultIndex: number;
  results: ArrayLike<SpeechRecognitionResultLike>;
}
interface SpeechRecognitionLike extends EventTarget {
  continuous: boolean;
  interimResults: boolean;
  lang: string;
  start(): void;
  stop(): void;
  abort(): void;
  onresult: ((ev: SpeechRecognitionEventLike) => void) | null;
  onerror: ((ev: Event & { error?: string }) => void) | null;
  onend: (() => void) | null;
}
type SpeechRecognitionCtor = new () => SpeechRecognitionLike;

function getRecognitionCtor(): SpeechRecognitionCtor | null {
  if (typeof window === "undefined") return null;
  const w = window as unknown as {
    SpeechRecognition?: SpeechRecognitionCtor;
    webkitSpeechRecognition?: SpeechRecognitionCtor;
  };
  return w.SpeechRecognition ?? w.webkitSpeechRecognition ?? null;
}

export function isSpeechRecognitionSupported(): boolean {
  return getRecognitionCtor() !== null;
}

export function isSpeechSynthesisSupported(): boolean {
  return typeof window !== "undefined" && "speechSynthesis" in window;
}

export class VoiceListener {
  private recognition: SpeechRecognitionLike | null = null;
  private cb: VoiceListenerCallbacks;
  private wantListening = false;
  private paused = false;
  private running = false;

  constructor(callbacks: VoiceListenerCallbacks) {
    this.cb = callbacks;
  }

  start() {
    const Ctor = getRecognitionCtor();
    if (!Ctor) {
      this.cb.onError("SPEECH RECOGNITION NOT SUPPORTED - TYPE INSTEAD");
      this.cb.onStatus("error");
      return;
    }
    this.wantListening = true;
    this.paused = false;

    const rec = new Ctor();
    rec.continuous = false; // one utterance per turn = faster hand-off to the model
    rec.interimResults = true;
    rec.lang = navigator.language || "en-US";

    rec.onresult = (ev) => {
      let text = "";
      let final = false;
      for (let i = ev.resultIndex; i < ev.results.length; i++) {
        text += ev.results[i][0].transcript;
        if (ev.results[i].isFinal) final = true;
      }
      text = text.trim();
      if (!text) return;
      if (final) this.cb.onFinal(text);
      else this.cb.onInterim(text);
    };

    rec.onerror = (ev) => {
      const code = (ev as { error?: string }).error;
      if (code === "not-allowed" || code === "service-not-allowed") {
        this.fatal("MIC ACCESS DENIED - ALLOW IT IN BROWSER SETTINGS");
      } else if (code === "network") {
        this.fatal("SPEECH RECOGNITION NEEDS INTERNET - TYPE INSTEAD");
      } else if (code === "audio-capture") {
        this.fatal("NO MICROPHONE FOUND");
      }
      // "no-speech" / "aborted": harmless, onend restarts the listener.
    };

    rec.onend = () => {
      this.running = false;
      if (this.wantListening && !this.paused) {
        setTimeout(() => this.begin(), 150);
      } else if (!this.wantListening) {
        this.cb.onStatus("idle");
      }
    };

    this.recognition = rec;
    this.begin();
  }

  private begin() {
    if (!this.recognition || this.running || !this.wantListening || this.paused) return;
    try {
      this.recognition.start();
      this.running = true;
      this.cb.onStatus("listening");
    } catch {
      // start() throws if already started; ignore
    }
  }

  private fatal(message: string) {
    this.wantListening = false;
    this.cb.onError(message);
    this.cb.onStatus("error");
    try {
      this.recognition?.abort();
    } catch {
      // ignore
    }
  }

  /** Stop hearing (e.g. while the assistant is speaking). */
  pause() {
    this.paused = true;
    try {
      this.recognition?.abort();
    } catch {
      // ignore
    }
  }

  resume() {
    if (!this.wantListening) return;
    this.paused = false;
    this.begin();
  }

  stop() {
    this.wantListening = false;
    this.paused = false;
    try {
      this.recognition?.abort();
    } catch {
      // ignore
    }
    this.recognition = null;
    this.running = false;
    this.cb.onStatus("idle");
  }
}

/** Speaks sentences one after another; can be cancelled instantly. */
export class Speaker {
  private chain: Promise<void> = Promise.resolve();
  private generation = 0;
  // Chrome can garbage-collect an utterance mid-speech and never fire onend;
  // holding references avoids that.
  private live = new Set<SpeechSynthesisUtterance>();

  enqueue(text: string) {
    if (!isSpeechSynthesisSupported() || !text) return;
    const gen = this.generation;
    this.chain = this.chain.then(
      () =>
        new Promise<void>((resolve) => {
          if (gen !== this.generation) return resolve();
          const u = new SpeechSynthesisUtterance(text);
          u.rate = 1.05;
          u.pitch = 0.9;
          const done = () => {
            this.live.delete(u);
            resolve();
          };
          u.onend = done;
          u.onerror = done;
          this.live.add(u);
          window.speechSynthesis.speak(u);
        }),
    );
  }

  /** Resolves when everything queued so far has been spoken (or cancelled). */
  whenIdle(): Promise<void> {
    return this.chain;
  }

  cancel() {
    this.generation++;
    if (isSpeechSynthesisSupported()) window.speechSynthesis.cancel();
    this.live.clear();
    this.chain = Promise.resolve();
  }
}

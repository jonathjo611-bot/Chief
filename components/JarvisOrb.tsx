"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { createOrbScene, type OrbSceneApi } from "@/lib/orbScene";
import {
  Speaker,
  VoiceListener,
  isSpeechRecognitionSupported,
} from "@/lib/voiceControl";
import {
  OllamaError,
  cleanForSpeech,
  describeError,
  streamChat,
  takeSentences,
  warmUp,
  type ChatMessage,
} from "@/lib/ollama";
import { COMMAND_REPLY, matchCommand } from "@/lib/commands";

type Phase = "idle" | "thinking" | "speaking";

export default function JarvisOrb() {
  const containerRef = useRef<HTMLDivElement>(null);
  const sceneRef = useRef<OrbSceneApi | null>(null);
  const listenerRef = useRef<VoiceListener | null>(null);
  const speakerRef = useRef<Speaker | null>(null);
  const abortRef = useRef<AbortController | null>(null);
  const historyRef = useRef<ChatMessage[]>([]);
  const runIdRef = useRef(0);

  const [micOn, setMicOn] = useState(false);
  const [phase, setPhase] = useState<Phase>("idle");
  const [transcript, setTranscript] = useState("");
  const [reply, setReply] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [micSupported, setMicSupported] = useState(true);
  const [typed, setTyped] = useState("");

  useEffect(() => {
    setMicSupported(isSpeechRecognitionSupported());
  }, []);

  useEffect(() => {
    const container = containerRef.current;
    if (!container) return;
    const scene = createOrbScene(container);
    sceneRef.current = scene;
    return () => {
      runIdRef.current++;
      abortRef.current?.abort();
      speakerRef.current?.cancel();
      listenerRef.current?.stop();
      listenerRef.current = null;
      scene.dispose();
      sceneRef.current = null;
    };
  }, []);

  /** Handle one user turn (spoken or typed). */
  const ask = useCallback(async (text: string) => {
    const clean = text.trim();
    if (!clean) return;

    // A new turn interrupts whatever was happening.
    abortRef.current?.abort();
    const speaker = (speakerRef.current ??= new Speaker());
    speaker.cancel();
    const runId = ++runIdRef.current;
    const isCurrent = () => runId === runIdRef.current;

    setError(null);
    setTranscript(clean);
    setReply("");
    // Pause the mic so the assistant never hears its own voice.
    listenerRef.current?.pause();

    const finish = () => {
      if (!isCurrent()) return;
      setPhase("idle");
      listenerRef.current?.resume();
    };

    // 1) Instant local commands: no model, no waiting.
    const command = matchCommand(clean);
    if (command) {
      if (command === "zoom-in") sceneRef.current?.zoomIn();
      if (command === "zoom-out") sceneRef.current?.zoomOut();
      if (command === "reset") sceneRef.current?.resetView();
      const line = COMMAND_REPLY[command];
      setReply(line);
      setPhase("speaking");
      speaker.enqueue(line);
      await speaker.whenIdle();
      finish();
      return;
    }

    // 2) Everything else goes to Ollama, spoken sentence by sentence.
    const ac = new AbortController();
    abortRef.current = ac;
    setPhase("thinking");

    let shown = "";
    let buffer = "";
    const speakText = (t: string) => {
      const c = cleanForSpeech(t);
      if (!c) return;
      setPhase("speaking");
      speaker.enqueue(c);
    };

    try {
      const full = await streamChat(
        [...historyRef.current, { role: "user", content: clean }],
        ac.signal,
        (token) => {
          if (!isCurrent()) return;
          shown += token;
          setReply(shown);
          buffer += token;
          const { sentences, rest } = takeSentences(buffer);
          buffer = rest;
          sentences.forEach(speakText);
        },
      );
      if (!isCurrent()) return;
      speakText(buffer); // whatever is left after the last full stop
      historyRef.current = [
        ...historyRef.current,
        { role: "user" as const, content: clean },
        { role: "assistant" as const, content: full },
      ].slice(-8);
      await speaker.whenIdle();
    } catch (err) {
      if (!(err instanceof OllamaError && err.code === "ABORTED") && isCurrent()) {
        setError(describeError(err));
      }
    } finally {
      finish();
    }
  }, []);

  const stopAll = useCallback(() => {
    runIdRef.current++;
    abortRef.current?.abort();
    speakerRef.current?.cancel();
    listenerRef.current?.stop();
    listenerRef.current = null;
    setMicOn(false);
    setPhase("idle");
  }, []);

  const startMic = useCallback(() => {
    if (listenerRef.current) return;
    setError(null);
    warmUp(); // load the model now so the first answer is quick
    const listener = new VoiceListener({
      onInterim: (t) => setTranscript(t),
      onFinal: (t) => void ask(t),
      onStatus: (status) => setMicOn(status === "listening"),
      onError: (msg) => {
        setError(msg);
        listenerRef.current = null;
      },
    });
    listenerRef.current = listener;
    listener.start();
  }, [ask]);

  const toggleMic = useCallback(() => {
    if (listenerRef.current) stopAll();
    else startMic();
  }, [startMic, stopAll]);

  const submitTyped = (e: React.FormEvent) => {
    e.preventDefault();
    const t = typed;
    setTyped("");
    void ask(t);
  };

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      const el = e.target as HTMLElement | null;
      if (el && (el.tagName === "INPUT" || el.tagName === "TEXTAREA")) return;
      switch (e.key) {
        case "+":
        case "=":
          sceneRef.current?.zoomIn();
          break;
        case "-":
        case "_":
          sceneRef.current?.zoomOut();
          break;
        case "r":
        case "R":
          sceneRef.current?.resetView();
          break;
        case "m":
        case "M":
          toggleMic();
          break;
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [toggleMic]);

  const busy = phase !== "idle";
  const statusText =
    phase === "thinking"
      ? "THINKING..."
      : phase === "speaking"
        ? "SPEAKING..."
        : micOn
          ? "LISTENING..."
          : "READY";

  return (
    <>
      <div ref={containerRef} className="orb-root" />

      <div className="overlay-vignette" />

      <div className="hud hud-title">C.H.I.E.F.</div>

      <div className="hud hud-hint">
        <div>
          <span className="key">DRAG</span> spin&nbsp;&nbsp;
          <span className="key">PINCH</span> zoom
        </div>
        <div>
          <span className="key">M</span> mic&nbsp;&nbsp;
          <span className="key">R</span> reset&nbsp;&nbsp;
          <span className="key">+/−</span> zoom
        </div>
      </div>

      <div className="hud hud-controls">
        <div className={`transcript-panel${transcript || reply ? " visible" : ""}`}>
          {transcript && <div className="transcript-line">“{transcript}”</div>}
          {reply && <div className="reply-line">{reply}</div>}
        </div>

        {error && <div className="hud-error">{error}</div>}
        {!micSupported && (
          <div className="hud-error">VOICE INPUT NOT SUPPORTED HERE - TYPE BELOW</div>
        )}

        <div className={`status-line${busy ? " busy" : ""}`}>{statusText}</div>

        <div className="hud-row">
          <button
            type="button"
            className="hud-btn hud-btn-mic"
            aria-pressed={micOn}
            onClick={toggleMic}
            disabled={!micSupported}
          >
            <span className={`mic-dot${micOn ? " live" : ""}`} />
            {!micOn ? "TAP TO SPEAK" : busy ? "TAP TO STOP" : "LISTENING…"}
          </button>
        </div>

        <form className="text-form" onSubmit={submitTyped}>
          <input
            className="text-input"
            type="text"
            value={typed}
            onChange={(e) => setTyped(e.target.value)}
            placeholder="or type here…"
            aria-label="Type a message to CHIEF"
            autoComplete="off"
          />
          <button type="submit" className="hud-btn" disabled={!typed.trim()}>
            SEND
          </button>
        </form>

        <div className="hud-row">
          <button type="button" className="hud-btn" onClick={() => sceneRef.current?.zoomIn()} aria-label="Zoom in">
            +
          </button>
          <button type="button" className="hud-btn" onClick={() => sceneRef.current?.zoomOut()} aria-label="Zoom out">
            −
          </button>
          <button type="button" className="hud-btn" onClick={() => sceneRef.current?.resetView()}>
            RESET
          </button>
        </div>
      </div>
    </>
  );
}

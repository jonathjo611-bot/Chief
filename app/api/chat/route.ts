/**
 * Streaming proxy to a local Ollama server.
 *
 * The browser only ever talks to this route, so there are no CORS or
 * mixed-content problems, and any API key stays on the server.
 *
 * Config (see .env.example):
 *   OLLAMA_URL      default http://127.0.0.1:11434
 *   OLLAMA_MODEL    default llama3.2:3b
 *   OLLAMA_API_KEY  optional - local Ollama needs none
 */

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

const OLLAMA_URL = (process.env.OLLAMA_URL ?? "http://127.0.0.1:11434").replace(/\/$/, "");
const MODEL = process.env.OLLAMA_MODEL ?? "llama3.2:3b";
const API_KEY = process.env.OLLAMA_API_KEY;

const SYSTEM_PROMPT =
  "You are CHIEF, a voice assistant. Your replies are spoken aloud, so answer in one " +
  "or two short, plain sentences. No markdown, no lists, no emoji, no code blocks. " +
  "If you don't know something, say so briefly.";

type Role = "user" | "assistant";
interface ChatMessage {
  role: Role;
  content: string;
}

function sanitize(input: unknown): ChatMessage[] {
  if (!Array.isArray(input)) return [];
  return input
    .filter(
      (m): m is ChatMessage =>
        !!m &&
        typeof m === "object" &&
        ((m as ChatMessage).role === "user" || (m as ChatMessage).role === "assistant") &&
        typeof (m as ChatMessage).content === "string",
    )
    .slice(-8) // short history keeps the prompt small and fast
    .map((m) => ({ role: m.role, content: m.content.slice(0, 1000) }));
}

function errorResponse(code: string, status = 502) {
  return Response.json({ error: code }, { status });
}

export async function POST(req: Request) {
  let body: { messages?: unknown; warmup?: boolean } = {};
  try {
    body = await req.json();
  } catch {
    // empty body is fine for warm-up
  }

  const warmup = body.warmup === true;
  const headers: Record<string, string> = { "Content-Type": "application/json" };
  if (API_KEY) headers.Authorization = `Bearer ${API_KEY}`;

  try {
    const upstream = await fetch(`${OLLAMA_URL}/api/chat`, {
      method: "POST",
      headers,
      signal: req.signal,
      body: JSON.stringify({
        model: MODEL,
        // An empty message list just loads the model into memory.
        messages: warmup
          ? []
          : [{ role: "system", content: SYSTEM_PROMPT }, ...sanitize(body.messages)],
        stream: !warmup,
        keep_alive: "30m", // keep the model loaded between questions
        options: { num_predict: 120, temperature: 0.6, num_ctx: 2048 },
      }),
    });

    if (upstream.status === 404) return errorResponse("MODEL_NOT_FOUND", 404);
    if (!upstream.ok || !upstream.body) return errorResponse("OLLAMA_ERROR");

    if (warmup) return Response.json({ ok: true });

    return new Response(upstream.body, {
      headers: {
        "Content-Type": "application/x-ndjson",
        "Cache-Control": "no-store",
      },
    });
  } catch {
    return errorResponse("OLLAMA_UNREACHABLE");
  }
}

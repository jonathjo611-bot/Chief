/**
 * Client for the /api/chat proxy (which streams from Ollama).
 * Tokens are delivered as they arrive so speech can start before the
 * full answer is finished.
 */

export interface ChatMessage {
  role: "user" | "assistant";
  content: string;
}

export type OllamaErrorCode =
  | "OLLAMA_UNREACHABLE"
  | "MODEL_NOT_FOUND"
  | "OLLAMA_ERROR"
  | "ABORTED";

export class OllamaError extends Error {
  code: OllamaErrorCode;
  constructor(code: OllamaErrorCode) {
    super(code);
    this.code = code;
  }
}

export function describeError(err: unknown): string {
  const code = err instanceof OllamaError ? err.code : "OLLAMA_UNREACHABLE";
  switch (code) {
    case "MODEL_NOT_FOUND":
      return "MODEL NOT FOUND - RUN: ollama pull <model>";
    case "OLLAMA_ERROR":
      return "OLLAMA RETURNED AN ERROR";
    default:
      return "OLLAMA NOT REACHABLE - IS IT RUNNING?";
  }
}

/** Load the model into memory ahead of the first question. Never throws. */
export function warmUp(): void {
  fetch("/api/chat", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ warmup: true }),
  }).catch(() => {});
}

export async function streamChat(
  messages: ChatMessage[],
  signal: AbortSignal,
  onToken: (token: string) => void,
): Promise<string> {
  let res: Response;
  try {
    res = await fetch("/api/chat", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ messages }),
      signal,
    });
  } catch {
    throw new OllamaError(signal.aborted ? "ABORTED" : "OLLAMA_UNREACHABLE");
  }

  if (!res.ok || !res.body) {
    let code: OllamaErrorCode = "OLLAMA_ERROR";
    try {
      const data = (await res.json()) as { error?: OllamaErrorCode };
      if (data.error) code = data.error;
    } catch {
      // keep default
    }
    throw new OllamaError(code);
  }

  const reader = res.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  let full = "";

  const handleLine = (line: string) => {
    if (!line.trim()) return;
    try {
      const obj = JSON.parse(line) as { message?: { content?: string } };
      const token = obj.message?.content;
      if (token) {
        full += token;
        onToken(token);
      }
    } catch {
      // ignore a partial/garbled line
    }
  };

  try {
    for (;;) {
      const { done, value } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });
      let nl: number;
      while ((nl = buffer.indexOf("\n")) >= 0) {
        handleLine(buffer.slice(0, nl));
        buffer = buffer.slice(nl + 1);
      }
    }
    handleLine(buffer);
  } catch {
    if (signal.aborted) throw new OllamaError("ABORTED");
    throw new OllamaError("OLLAMA_UNREACHABLE");
  }

  return full;
}

/**
 * Pull complete sentences off the front of a streaming buffer so each one
 * can be spoken as soon as it is ready.
 */
export function takeSentences(buffer: string): { sentences: string[]; rest: string } {
  const sentences: string[] = [];
  let rest = buffer;
  for (;;) {
    // A terminator only counts when whitespace follows, so "3.5" isn't split.
    const m = /[.!?]+["')\]]*\s|\n/.exec(rest);
    let cut = m ? m.index + m[0].length : -1;
    if (cut < 0 && rest.length > 80) {
      // Long clause without a full stop: speak up to the last comma so the
      // first words come out sooner.
      const comma = rest.lastIndexOf(", ");
      if (comma > 30) cut = comma + 2;
    }
    if (cut < 0) break;
    const sentence = rest.slice(0, cut).trim();
    if (sentence) sentences.push(sentence);
    rest = rest.slice(cut);
  }
  return { sentences, rest };
}

/** Strip characters that text-to-speech reads out awkwardly. */
export function cleanForSpeech(text: string): string {
  return text
    .replace(/```[\s\S]*?```/g, " ")
    .replace(/[*_#`>~|]/g, "")
    .replace(/\s+/g, " ")
    .trim();
}

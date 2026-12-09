/**
 * Instant local commands. These never touch the model, so they respond with
 * zero latency and work with no Ollama running.
 */

export type Command = "zoom-in" | "zoom-out" | "reset" | null;

export function matchCommand(text: string): Command {
  const t = text.toLowerCase().trim();
  if (/\bzoom in\b|\bcloser\b/.test(t)) return "zoom-in";
  if (/\bzoom out\b|\bfurther\b|\bback up\b/.test(t)) return "zoom-out";
  if (/\breset\b|\brecenter\b/.test(t)) return "reset";
  return null;
}

export const COMMAND_REPLY: Record<Exclude<Command, null>, string> = {
  "zoom-in": "Zooming in.",
  "zoom-out": "Zooming out.",
  reset: "Resetting view.",
};

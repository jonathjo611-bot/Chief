"use client";

import { useEffect } from "react";

/**
 * Registers the service worker in production only. In `npm run dev` it is
 * skipped (and any old one is removed) so you never see stale code.
 */
export default function ServiceWorkerRegistrar() {
  useEffect(() => {
    if (!("serviceWorker" in navigator)) return;

    if (process.env.NODE_ENV !== "production") {
      navigator.serviceWorker
        .getRegistrations()
        .then((regs) => regs.forEach((r) => r.unregister()))
        .catch(() => {});
      return;
    }

    navigator.serviceWorker.register("/sw.js").catch(() => {
      // Non-fatal: the app still works without offline caching.
    });
  }, []);

  return null;
}

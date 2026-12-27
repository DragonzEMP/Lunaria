import { useEffect } from "react";
import { useAppStore } from "../../store/useAppStore";

export function Toast() {
  const message = useAppStore((s) => s.toastMessage);
  const setToast = useAppStore((s) => s.setToast);

  useEffect(() => {
    if (!message) return;
    const t = setTimeout(() => setToast(null), 4200);
    return () => clearTimeout(t);
  }, [message, setToast]);

  if (!message) return null;
  return (
    <div className="pointer-events-none fixed bottom-24 left-1/2 z-[90] -translate-x-1/2 rounded-full border border-[var(--lunaria-secondary)]/40 bg-[var(--lunaria-surface)] px-4 py-2 text-sm shadow-lg">
      {message}
    </div>
  );
}
export function Shimmer({ className = "" }: { className?: string }) {
  return <div className={`lunaria-shimmer rounded-lg bg-white/[0.06] ${className}`} aria-hidden />;
}

export function ShimmerCardGrid({ count = 8 }: { count?: number }) {
  return (
    <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">
      {Array.from({ length: count }, (_, i) => (
        <div key={i} className="space-y-2">
          <Shimmer className="aspect-square w-full rounded-xl" />
          <Shimmer className="h-3 w-3/4" />
          <Shimmer className="h-2 w-1/2" />
        </div>
      ))}
    </div>
  );
}

export function ShimmerListRows({ count = 6 }: { count?: number }) {
  return (
    <ul className="space-y-2">
      {Array.from({ length: count }, (_, i) => (
        <li key={i} className="flex items-center gap-3 px-2 py-2">
          <Shimmer className="size-12 shrink-0 rounded-md" />
          <div className="min-w-0 flex-1 space-y-2">
            <Shimmer className="h-3 w-full max-w-[240px]" />
            <Shimmer className="h-2 w-24" />
          </div>
        </li>
      ))}
    </ul>
  );
}

export function ShimmerLyrics({ count = 8 }: { count?: number }) {
  return (
    <div className="space-y-3 px-1">
      {Array.from({ length: count }, (_, i) => (
        <Shimmer key={i} className={`h-4 ${i % 3 === 0 ? "w-full" : "w-[85%]"}`} />
      ))}
    </div>
  );
}
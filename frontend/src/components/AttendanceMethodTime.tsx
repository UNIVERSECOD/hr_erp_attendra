const methods: Record<string, { icon: string; label: string }> = {
  ANPR: { icon: '🚗', label: 'Nəqliyyat (ANPR)' },
  FACE: { icon: '👤', label: 'Üz tanıma' },
  CARD: { icon: '💳', label: 'Kart' },
  ACCESS: { icon: '↔', label: 'Giriş terminalı' },
  MANUAL: { icon: '✎', label: 'Əl ilə düzəliş' },
}

export default function AttendanceMethodTime({ time, method }: { time: string; method?: string }) {
  const source = method ? methods[method] : undefined
  return <span className="inline-flex items-center gap-1.5 whitespace-nowrap">
    {time}
    {source && <span role="img" aria-label={source.label} title={source.label}>{source.icon}</span>}
  </span>
}

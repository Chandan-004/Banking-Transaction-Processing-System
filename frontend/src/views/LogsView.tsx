import { useState } from 'react';
import { Check, Copy, Search, Trash2 } from 'lucide-react';
import type { MdcLogEntry } from '../types/banking';

interface LogsViewProps {
  logs: MdcLogEntry[];
  onClear: () => void;
}

export function LogsView({ logs, onClear }: LogsViewProps) {
  const [levelFilter, setLevelFilter] = useState<'ALL' | 'SUCCESS' | 'WARN' | 'INFO'>('ALL');
  const [search, setSearch] = useState('');
  const [copied, setCopied] = useState(false);

  const filtered = logs.filter((entry) => {
    const matchesLevel = levelFilter === 'ALL' || entry.level === levelFilter;
    const q = search.trim().toLowerCase();
    const matchesQuery =
      !q ||
      entry.message.toLowerCase().includes(q) ||
      entry.txId.toLowerCase().includes(q) ||
      entry.thread.toLowerCase().includes(q) ||
      entry.errorCategory.toLowerCase().includes(q);
    return matchesLevel && matchesQuery;
  });

  const handleCopyAll = async () => {
    const text = filtered
      .map(
        (l) =>
          `${l.timestamp} [${l.thread}] ${l.level} [txId=${l.txId} account=${l.account} op=${l.op} result=${l.result} duration=${l.durationMs}ms errorCategory=${l.errorCategory}] - ${l.message}`
      )
      .join('\n');
    await navigator.clipboard.writeText(text);
    setCopied(true);
    window.setTimeout(() => setCopied(false), 1800);
  };

  return (
    <div className="space-y-4 animate-view-enter">
      <div className="surface-card p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-1.5">
          {(['ALL', 'SUCCESS', 'WARN', 'INFO'] as const).map((lvl) => (
            <button
              key={lvl}
              type="button"
              onClick={() => setLevelFilter(lvl)}
              className={`px-3 py-1.5 rounded-lg text-xs font-mono font-semibold border cursor-pointer transition-all ${
                levelFilter === lvl
                  ? 'bg-[#171A1E] text-white border-[#0B0D0F]'
                  : 'bg-[#FAFAF8] text-[#5C6168] border-[#E5E5E0] hover:text-[#141619]'
              }`}
            >
              {lvl}
            </button>
          ))}
        </div>

        <div className="flex items-center gap-2">
          <div className="relative">
            <Search className="w-3.5 h-3.5 text-[#8A8F96] absolute left-2.5 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Filter txId, thread, category..."
              className="field-input !py-1.5 !pl-8 !text-xs font-mono w-56"
            />
          </div>

          <button type="button" onClick={handleCopyAll} className="tactile-btn tactile-btn-light text-xs !py-1.5 !px-3">
            {copied ? <Check className="w-3.5 h-3.5 text-[#1E5E43]" /> : <Copy className="w-3.5 h-3.5" />}
            <span>{copied ? 'Copied' : 'Copy'}</span>
          </button>

          <button type="button" onClick={onClear} className="tactile-btn tactile-btn-light text-xs !py-1.5 !px-3">
            <Trash2 className="w-3.5 h-3.5" />
            <span>Clear</span>
          </button>
        </div>
      </div>

      <div className="mac-shell">
        <div className="mac-bar">
          <div className="flex items-center gap-1.5">
            <span className="w-2.5 h-2.5 rounded-full bg-[#FF5F56]" />
            <span className="w-2.5 h-2.5 rounded-full bg-[#FFBD2E]" />
            <span className="w-2.5 h-2.5 rounded-full bg-[#27C93F]" />
            <span className="ml-2 text-[11px] font-mono text-[#5C6168]">
              c.e.b.s.BankingTransactionEngine | MDC Structured Trace ({filtered.length})
            </span>
          </div>
          <span className="text-[10px] font-mono font-semibold text-[#1E5E43] bg-[#EAF4EE] px-2 py-0.5 rounded border border-[#BBDCC7]">
            ASYNC FILE + STDOUT
          </span>
        </div>

        <div className="bg-[#141619] text-[#D8DEE9] p-4 h-[460px] overflow-y-auto font-mono text-[11.5px] space-y-1.5">
          {filtered.length === 0 ? (
            <div className="text-[#8A8F96] py-12 text-center">No matching MDC log entries.</div>
          ) : (
            filtered.map((entry) => {
              const levelColor =
                entry.level === 'SUCCESS'
                  ? 'text-emerald-400'
                  : entry.level === 'WARN'
                  ? 'text-amber-400'
                  : entry.level === 'ERROR'
                  ? 'text-rose-400'
                  : 'text-sky-400';

              return (
                <div key={entry.id} className="leading-relaxed break-all border-b border-white/[0.04] pb-1">
                  <span className="text-[#7B838E]">{entry.timestamp}</span>{' '}
                  <span className="text-[#9BA3AE]">[{entry.thread}]</span>{' '}
                  <span className={`font-bold ${levelColor}`}>{entry.level}</span>{' '}
                  <span className="text-white">{entry.message}</span>{' '}
                  <span className="text-[#7B838E]">
                    [txId={entry.txId} account={entry.account} op={entry.op} result={entry.result} duration=
                    {entry.durationMs}ms errorCategory={entry.errorCategory}]
                  </span>
                </div>
              );
            })
          )}
        </div>
      </div>
    </div>
  );
}

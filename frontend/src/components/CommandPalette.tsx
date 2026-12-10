import { useEffect, useState } from 'react';
import { ArrowRight, Cpu, Database, LayoutDashboard, Search, Send, ShieldAlert, Terminal } from 'lucide-react';
import type { NavTab } from '../types/banking';

interface CommandItem {
  id: string;
  label: string;
  hint: string;
  icon: typeof LayoutDashboard;
  action: () => void;
}

interface CommandPaletteProps {
  open: boolean;
  onClose: () => void;
  onNavigate: (tab: NavTab) => void;
  onRunRace: () => void;
  onInspectSql: () => void;
  onRunSuite50k: () => void;
}

export function CommandPalette({
  open,
  onClose,
  onNavigate,
  onRunRace,
  onInspectSql,
  onRunSuite50k,
}: CommandPaletteProps) {
  const [query, setQuery] = useState('');

  useEffect(() => {
    if (!open) setQuery('');
  }, [open]);

  if (!open) return null;

  const items: CommandItem[] = [
    { id: 'nav-overview', label: 'Go to Overview & Treasury', hint: 'Key 1', icon: LayoutDashboard, action: () => onNavigate('overview') },
    { id: 'nav-transfer', label: 'Go to Wire & Idempotency Lab', hint: 'Key 2', icon: Send, action: () => onNavigate('transfer') },
    { id: 'nav-bench', label: 'Go to 50K Concurrency Benchmark', hint: 'Key 3', icon: Cpu, action: () => onNavigate('benchmark') },
    { id: 'nav-sql', label: 'Go to SQL Optimization & EXPLAIN', hint: 'Key 4', icon: Database, action: () => onNavigate('sql') },
    { id: 'nav-logs', label: 'Go to SLF4J MDC Log Stream', hint: 'Key 5', icon: Terminal, action: () => onNavigate('logs') },
    { id: 'act-race', label: 'Run Mandatory Rs. 10,000 Race Attack Test', hint: 'Action', icon: ShieldAlert, action: () => { onNavigate('benchmark'); onRunRace(); } },
    { id: 'act-suite', label: 'Execute 50,000 Txns Across 1, 5, 10, 20 Threads', hint: 'Action', icon: Cpu, action: () => { onNavigate('benchmark'); onRunSuite50k(); } },
    { id: 'act-sql', label: 'Inspect SQL EXPLAIN Plan & Timings', hint: 'Action', icon: Database, action: () => { onNavigate('sql'); onInspectSql(); } },
  ];

  const filtered = items.filter((i) => i.label.toLowerCase().includes(query.toLowerCase()));

  return (
    <div
      className="fixed inset-0 z-50 bg-black/30 backdrop-blur-[2px] flex items-start justify-center pt-24 px-4"
      onClick={onClose}
    >
      <div
        className="mac-shell w-full max-w-lg animate-view-enter"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center gap-2.5 px-4 py-3 border-b border-[#E5E5E0] bg-white">
          <Search className="w-4 h-4 text-[#8A8F96]" />
          <input
            type="text"
            autoFocus
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Jump to view or run engine command..."
            className="w-full text-sm bg-transparent focus:outline-none text-[#141619] placeholder:text-[#8A8F96]"
          />
          <button type="button" onClick={onClose} className="keycap cursor-pointer">
            ESC
          </button>
        </div>

        <div className="max-h-72 overflow-y-auto p-2 bg-[#FAFAF8] space-y-1">
          {filtered.length === 0 ? (
            <div className="py-6 text-center text-xs text-[#8A8F96]">No matching commands</div>
          ) : (
            filtered.map((item) => {
              const Icon = item.icon;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => {
                    item.action();
                    onClose();
                  }}
                  className="w-full flex items-center justify-between px-3 py-2.5 rounded-lg text-left text-xs font-medium text-[#141619] hover:bg-white hover:shadow-sm border border-transparent hover:border-[#E5E5E0] transition-all cursor-pointer"
                >
                  <span className="flex items-center gap-2.5">
                    <Icon className="w-4 h-4 text-[#5C6168]" />
                    <span>{item.label}</span>
                  </span>
                  <span className="flex items-center gap-1.5 text-[10px] font-mono text-[#8A8F96]">
                    <span>{item.hint}</span>
                    <ArrowRight className="w-3 h-3" />
                  </span>
                </button>
              );
            })
          )}
        </div>
      </div>
    </div>
  );
}

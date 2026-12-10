import { useEffect, useState } from 'react';
import {
  CheckCircle2,
  Command,
  Cpu,
  Database,
  Landmark,
  LayoutDashboard,
  RefreshCw,
  Send,
  Terminal,
  XCircle,
} from 'lucide-react';
import { CommandPalette } from './components/CommandPalette';
import { useBankingEngine } from './hooks/useBankingEngine';
import type { NavTab } from './types/banking';
import { BenchmarkView } from './views/BenchmarkView';
import { LogsView } from './views/LogsView';
import { OverviewView } from './views/OverviewView';
import { SqlOptimizationView } from './views/SqlOptimizationView';
import { TransferView } from './views/TransferView';

const NAV_ITEMS: { id: NavTab; label: string; keyHint: string; icon: typeof LayoutDashboard }[] = [
  { id: 'overview', label: 'Overview', keyHint: '1', icon: LayoutDashboard },
  { id: 'transfer', label: 'Wire & Idempotency', keyHint: '2', icon: Send },
  { id: 'benchmark', label: '50K Concurrency', keyHint: '3', icon: Cpu },
  { id: 'sql', label: 'SQL & EXPLAIN', keyHint: '4', icon: Database },
  { id: 'logs', label: 'MDC Logs', keyHint: '5', icon: Terminal },
];

export function App() {
  const [activeTab, setActiveTab] = useState<NavTab>('overview');
  const [paletteOpen, setPaletteOpen] = useState(false);

  const engine = useBankingEngine();

  // Keyboard shortcuts: Cmd/Ctrl+K for palette, 1-5 for tabs (when not typing in inputs)
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        setPaletteOpen((prev) => !prev);
        return;
      }
      if (e.key === 'Escape') {
        setPaletteOpen(false);
        return;
      }
      const tag = (e.target as HTMLElement)?.tagName;
      if (tag === 'INPUT' || tag === 'SELECT' || tag === 'TEXTAREA') return;
      const idx = Number(e.key) - 1;
      if (idx >= 0 && idx < NAV_ITEMS.length) {
        setActiveTab(NAV_ITEMS[idx].id);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, []);

  return (
    <div className="min-h-screen flex flex-col bg-[#F7F7F5] text-[#141619]">
      {/* Top Status & Telemetry Strip */}
      <div className="border-b border-[#E5E5E0] bg-white/90 backdrop-blur-sm">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 h-10 flex items-center justify-between text-[11px] font-mono">
          <div className="flex items-center gap-3">
            <span
              className={`inline-flex items-center gap-1.5 px-2 py-0.5 rounded-full border font-semibold ${
                engine.backendConnected
                  ? 'bg-[#EAF4EE] text-[#1E5E43] border-[#BBDCC7]'
                  : 'bg-[#FDF5E7] text-[#9A5B13] border-[#F2D5A5]'
              }`}
            >
              <span
                className={`w-1.5 h-1.5 rounded-full ${
                  engine.backendConnected ? 'bg-[#1E5E43] animate-pulse' : 'bg-[#9A5B13]'
                }`}
              />
              {engine.backendConnected ? 'JAVA 21 ENGINE :8080' : 'LOCAL SIMULATION MODE'}
            </span>
            <span className="hidden md:inline text-[#5C6168]">
              Pure Core Java 21 | Plain JDBC | HikariCP | Zero Spring Boot
            </span>
          </div>

          <div className="flex items-center gap-3 text-[#5C6168]">
            <span className="hidden sm:inline">
              Pool: <strong className="text-[#141619]">{engine.engineStatus?.pool ?? 'HikariCP'}</strong>
            </span>
            <span className="hidden sm:inline text-[#D5D5CE]">|</span>
            <span>
              Isolation: <strong className="text-[#141619]">{engine.engineStatus?.isolation ?? 'READ_COMMITTED'}</strong>
            </span>
          </div>
        </div>
      </div>

      {/* Main Sticky Workspace Header */}
      <header className="sticky top-0 z-30 border-b border-[#E5E5E0] bg-[#F7F7F5]/90 backdrop-blur-md">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 h-16 flex items-center justify-between gap-4">
          {/* Brand */}
          <button
            type="button"
            onClick={() => setActiveTab('overview')}
            className="flex items-center gap-3 text-left cursor-pointer"
          >
            <div className="w-9 h-9 rounded-xl bg-[#171A1E] text-white flex items-center justify-center shadow-sm border border-[#0B0D0F]">
              <Landmark className="w-4 h-4 text-emerald-400" />
            </div>
            <div>
              <div className="flex items-center gap-2">
                <span className="font-bold tracking-tight text-base text-[#141619] leading-none">
                  BankCore OS
                </span>
                <span className="text-[10px] font-mono font-semibold px-1.5 py-0.5 rounded bg-white text-[#5C6168] border border-[#E5E5E0]">
                  v2.1
                </span>
              </div>
              <span className="text-[11px] text-[#5C6168] block mt-0.5">
                Multi-Threaded Transaction Engine
              </span>
            </div>
          </button>

          {/* Desktop Segmented Navigation */}
          <nav className="hidden lg:flex items-center gap-1 p-1 rounded-xl bg-[#ECECE7] border border-[#DFDFD6]">
            {NAV_ITEMS.map((item) => {
              const Icon = item.icon;
              const active = activeTab === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => setActiveTab(item.id)}
                  className={`inline-flex items-center gap-2 px-3 py-1.5 rounded-lg text-xs font-semibold transition-all cursor-pointer ${
                    active
                      ? 'bg-white text-[#141619] shadow-sm border border-[#D3D3CB]'
                      : 'text-[#5C6168] hover:text-[#141619] border border-transparent'
                  }`}
                >
                  <Icon className="w-3.5 h-3.5" />
                  <span>{item.label}</span>
                  <span className="text-[10px] font-mono opacity-55">{item.keyHint}</span>
                </button>
              );
            })}
          </nav>

          {/* Right Controls */}
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={() => setPaletteOpen(true)}
              className="tactile-btn tactile-btn-light text-xs !py-1.5 !px-3"
              title="Open Command Palette"
            >
              <Command className="w-3.5 h-3.5 text-[#5C6168]" />
              <span className="hidden sm:inline">Actions</span>
              <span className="keycap !text-[10px] !py-0.5">Ctrl+K</span>
            </button>

            <button
              type="button"
              onClick={() => engine.refreshFromBackend()}
              className="tactile-btn tactile-btn-light text-xs !py-1.5 !px-2.5"
              title="Sync live state from backend"
            >
              <RefreshCw className="w-3.5 h-3.5 text-[#5C6168]" />
            </button>
          </div>
        </div>

        {/* Mobile / Tablet Navigation Bar */}
        <div className="lg:hidden border-t border-[#E5E5E0] px-4 py-2 flex items-center gap-1.5 overflow-x-auto bg-white/70">
          {NAV_ITEMS.map((item) => {
            const Icon = item.icon;
            const active = activeTab === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => setActiveTab(item.id)}
                className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold shrink-0 border cursor-pointer ${
                  active
                    ? 'bg-[#171A1E] text-white border-[#0B0D0F]'
                    : 'bg-white text-[#5C6168] border-[#E5E5E0]'
                }`}
              >
                <Icon className="w-3.5 h-3.5" />
                <span>{item.label}</span>
              </button>
            );
          })}
        </div>
      </header>

      {/* Main Active Workspace */}
      <main className="flex-1 max-w-7xl w-full mx-auto px-4 sm:px-6 py-7">
        {activeTab === 'overview' && (
          <OverviewView
            accounts={engine.accounts}
            selectedAccount={engine.selectedAccount}
            onSelectAccount={engine.setSelectedAccountId}
            totalBalance={engine.totalTreasuryBalance}
            metrics={engine.metrics}
            audits={engine.audits}
            pipeline={engine.pipeline}
            onNavigate={setActiveTab}
          />
        )}

        {activeTab === 'transfer' && (
          <TransferView
            accounts={engine.accounts}
            pipeline={engine.pipeline}
            lastCommittedTxId={engine.lastCommittedTxId}
            onExecute={engine.executeTransaction}
          />
        )}

        {activeTab === 'benchmark' && (
          <BenchmarkView
            suiteResults={engine.suiteResults}
            lastSingleBenchmark={engine.lastSingleBenchmark}
            raceResult={engine.raceResult}
            threadStats={engine.threadStats}
            onRunRace={engine.runRaceTest}
            onRunSingle={engine.runSingleBenchmark}
            onRunSuite={engine.runScalingSuite}
          />
        )}

        {activeTab === 'sql' && (
          <SqlOptimizationView
            report={engine.sqlReport}
            onInspect={engine.inspectSql}
          />
        )}

        {activeTab === 'logs' && (
          <LogsView logs={engine.logs} onClear={engine.clearLogs} />
        )}
      </main>

      {/* Footer */}
      <footer className="border-t border-[#E5E5E0] bg-white py-5 text-xs text-[#5C6168]">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 flex flex-col sm:flex-row items-center justify-between gap-2">
          <div className="flex items-center gap-2 font-medium">
            <Landmark className="w-3.5 h-3.5 text-[#141619]" />
            <span>BankCore OS (React + TypeScript + Pure Core Java 21 Engine)</span>
          </div>
          <div className="font-mono text-[11px] text-[#8A8F96]">
            Press keys 1 to 5 to switch tabs or Ctrl+K for commands
          </div>
        </div>
      </footer>

      {/* Floating Notification Banner */}
      {engine.toast && (
        <div
          role="status"
          onClick={engine.dismissToast}
          className={`fixed bottom-5 right-5 z-50 max-w-sm rounded-xl px-4 py-3 shadow-xl border flex items-start gap-3 cursor-pointer animate-view-enter ${
            engine.toast.ok
              ? 'bg-[#171A1E] text-white border-[#2E343D]'
              : 'bg-[#A62626] text-white border-[#821C1C]'
          }`}
        >
          {engine.toast.ok ? (
            <CheckCircle2 className="w-4 h-4 text-emerald-400 shrink-0 mt-0.5" />
          ) : (
            <XCircle className="w-4 h-4 text-rose-200 shrink-0 mt-0.5" />
          )}
          <div className="text-xs">
            <div className="font-bold">{engine.toast.title}</div>
            <div className="opacity-85 mt-0.5">{engine.toast.detail}</div>
          </div>
        </div>
      )}

      <CommandPalette
        open={paletteOpen}
        onClose={() => setPaletteOpen(false)}
        onNavigate={setActiveTab}
        onRunRace={engine.runRaceTest}
        onInspectSql={engine.inspectSql}
        onRunSuite50k={() => engine.runScalingSuite(50000)}
      />
    </div>
  );
}

export default App;

import {
  Activity,
  ArrowDownLeft,
  ArrowUpRight,
  CheckCircle2,
  Cpu,
  Filter,
  Lock,
  Repeat,
  Send,
  ShieldCheck,
  Undo2,
} from 'lucide-react';
import { LifecyclePipeline } from '../components/LifecyclePipeline';
import { TitaniumCard } from '../components/TitaniumCard';
import { formatInr, type PipelineVisualState } from '../hooks/useBankingEngine';
import type { AuditRecord, BankAccount, NavTab } from '../types/banking';

interface OverviewViewProps {
  accounts: BankAccount[];
  selectedAccount: BankAccount;
  onSelectAccount: (id: string) => void;
  totalBalance: number;
  metrics: {
    totalSubmissions: number;
    committed: number;
    rolledBack: number;
    duplicatesBlocked: number;
  };
  audits: AuditRecord[];
  pipeline: PipelineVisualState;
  onNavigate: (tab: NavTab) => void;
}

export function OverviewView({
  accounts,
  selectedAccount,
  onSelectAccount,
  totalBalance,
  metrics,
  audits,
  pipeline,
  onNavigate,
}: OverviewViewProps) {
  return (
    <div className="space-y-6 animate-view-enter">
      {/* Hero Portfolio + Corporate Titanium Card */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-stretch">
        <div className="lg:col-span-7 surface-card p-6 flex flex-col justify-between gap-6">
          <div>
            <div className="flex flex-wrap items-center justify-between gap-2 pb-4 border-b border-[#E5E5E0]">
              <div>
                <span className="text-[10px] font-mono uppercase tracking-[0.14em] text-[#5C6168] font-semibold">
                  Active Liquid Treasury
                </span>
                <div className="flex flex-wrap items-baseline gap-3 mt-1">
                  <h2 className="text-3xl sm:text-4xl font-extrabold font-mono tabular-nums tracking-tight text-[#141619]">
                    {formatInr(totalBalance)}
                  </h2>
                  <span className="inline-flex items-center gap-1 text-[11px] font-mono font-semibold px-2 py-0.5 rounded-full bg-[#EAF4EE] text-[#1E5E43] border border-[#BBDCC7]">
                    <ShieldCheck className="w-3 h-3" />
                    ACID Verified
                  </span>
                </div>
              </div>

              <span className="text-[11px] font-mono text-[#5C6168] bg-[#F7F7F5] px-2.5 py-1 rounded-md border border-[#E5E5E0]">
                {accounts.filter((a) => a.status === 'ACTIVE').length} Active Accounts
              </span>
            </div>

            {/* 4 Micro KPI Tiles */}
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 pt-4">
              <div className="p-3 rounded-xl bg-[#FAFAF8] border border-[#E5E5E0]">
                <div className="flex items-center justify-between text-[11px] text-[#5C6168]">
                  <span>Submissions</span>
                  <Activity className="w-3.5 h-3.5" />
                </div>
                <div className="text-xl font-bold font-mono tabular-nums text-[#141619] mt-1">
                  {metrics.totalSubmissions}
                </div>
              </div>

              <div className="p-3 rounded-xl bg-[#FAFAF8] border border-[#E5E5E0]">
                <div className="flex items-center justify-between text-[11px] text-[#5C6168]">
                  <span>Committed</span>
                  <CheckCircle2 className="w-3.5 h-3.5 text-[#1E5E43]" />
                </div>
                <div className="text-xl font-bold font-mono tabular-nums text-[#1E5E43] mt-1">
                  {metrics.committed}
                </div>
              </div>

              <div className="p-3 rounded-xl bg-[#FAFAF8] border border-[#E5E5E0]">
                <div className="flex items-center justify-between text-[11px] text-[#5C6168]">
                  <span>Rolled Back</span>
                  <Undo2 className="w-3.5 h-3.5 text-[#A62626]" />
                </div>
                <div className="text-xl font-bold font-mono tabular-nums text-[#A62626] mt-1">
                  {metrics.rolledBack}
                </div>
              </div>

              <div className="p-3 rounded-xl bg-[#FAFAF8] border border-[#E5E5E0]">
                <div className="flex items-center justify-between text-[11px] text-[#5C6168]">
                  <span>Dupe Blocked</span>
                  <Filter className="w-3.5 h-3.5 text-[#9A5B13]" />
                </div>
                <div className="text-xl font-bold font-mono tabular-nums text-[#9A5B13] mt-1">
                  {metrics.duplicatesBlocked}
                </div>
              </div>
            </div>
          </div>

          <div className="pt-4 border-t border-[#E5E5E0] flex flex-wrap items-center gap-2.5">
            <button
              type="button"
              onClick={() => onNavigate('transfer')}
              className="tactile-btn tactile-btn-dark"
            >
              <Send className="w-3.5 h-3.5 text-emerald-400" />
              <span>Send Wire</span>
            </button>
            <button
              type="button"
              onClick={() => onNavigate('benchmark')}
              className="tactile-btn tactile-btn-light"
            >
              <Cpu className="w-3.5 h-3.5 text-[#5C6168]" />
              <span>50K Benchmark</span>
            </button>
            <button
              type="button"
              onClick={() => onNavigate('sql')}
              className="tactile-btn tactile-btn-light"
            >
              <Lock className="w-3.5 h-3.5 text-[#5C6168]" />
              <span>SQL EXPLAIN</span>
            </button>
          </div>
        </div>

        <div className="lg:col-span-5">
          <TitaniumCard
            account={selectedAccount}
            accounts={accounts}
            onSelectAccount={onSelectAccount}
          />
        </div>
      </div>

      {/* 7-Step Lifecycle Pipeline */}
      <LifecyclePipeline pipeline={pipeline} />

      {/* Directory + Recent Audited Activity */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        {/* Commercial Accounts Directory */}
        <div className="lg:col-span-7 surface-card p-5 space-y-4">
          <div className="flex items-center justify-between pb-3 border-b border-[#E5E5E0]">
            <div>
              <h3 className="text-sm font-bold text-[#141619]">Accounts Ledger</h3>
              <p className="text-xs text-[#5C6168]">Locked per row with SELECT ... FOR UPDATE</p>
            </div>
            <span className="text-[11px] font-mono text-[#5C6168] bg-[#F7F7F5] px-2 py-0.5 rounded border border-[#E5E5E0]">
              InnoDB / H2
            </span>
          </div>

          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse">
              <thead>
                <tr className="border-b border-[#E5E5E0] text-[10px] font-mono uppercase text-[#8A8F96]">
                  <th className="py-2 px-3">Account</th>
                  <th className="py-2 px-3">Holder</th>
                  <th className="py-2 px-3 text-right">Balance</th>
                  <th className="py-2 px-3 text-center">Status</th>
                  <th className="py-2 px-3 text-right">Card</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#EFEFED]">
                {accounts.map((acc) => {
                  const isSelected = acc.id === selectedAccount.id;
                  return (
                    <tr
                      key={acc.id}
                      className={`transition-colors ${
                        isSelected ? 'bg-[#F5F7F5]' : 'hover:bg-[#FAFAF8]'
                      }`}
                    >
                      <td className="py-3 px-3">
                        <div className="font-mono text-xs font-semibold text-[#141619]">{acc.id}</div>
                        <div className="text-[11px] text-[#8A8F96]">{acc.tierLabel}</div>
                      </td>
                      <td className="py-3 px-3 text-xs font-medium text-[#141619]">{acc.customer}</td>
                      <td className="py-3 px-3 text-right font-mono text-xs font-bold tabular-nums text-[#141619]">
                        {formatInr(acc.balance)}
                      </td>
                      <td className="py-3 px-3 text-center">
                        <span
                          className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[10px] font-mono font-semibold border ${
                            acc.status === 'ACTIVE'
                              ? 'bg-[#EAF4EE] text-[#1E5E43] border-[#BBDCC7]'
                              : 'bg-[#FDF5E7] text-[#9A5B13] border-[#F2D5A5]'
                          }`}
                        >
                          {acc.status}
                        </span>
                      </td>
                      <td className="py-3 px-3 text-right">
                        <button
                          type="button"
                          onClick={() => onSelectAccount(acc.id)}
                          className={`keycap cursor-pointer ${
                            isSelected ? '!bg-[#171A1E] !text-white !border-[#0B0D0F]' : ''
                          }`}
                        >
                          {isSelected ? 'Viewing' : 'Inspect'}
                        </button>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>

        {/* Live Audited Activity Feed */}
        <div className="lg:col-span-5 surface-card p-5 space-y-4">
          <div className="flex items-center justify-between pb-3 border-b border-[#E5E5E0]">
            <div>
              <h3 className="text-sm font-bold text-[#141619]">Audited Activity</h3>
              <p className="text-xs text-[#5C6168]">Committed rows from transaction_audit</p>
            </div>
            <button
              type="button"
              onClick={() => onNavigate('logs')}
              className="text-[11px] font-mono font-semibold text-[#1E5E43] hover:underline cursor-pointer"
            >
              View MDC Logs
            </button>
          </div>

          {audits.length === 0 ? (
            <div className="py-10 text-center space-y-2">
              <div className="w-9 h-9 rounded-full bg-[#F7F7F5] border border-[#E5E5E0] mx-auto flex items-center justify-center text-[#8A8F96]">
                <Repeat className="w-4 h-4" />
              </div>
              <p className="text-xs font-medium text-[#5C6168]">No transactions committed yet</p>
              <button
                type="button"
                onClick={() => onNavigate('transfer')}
                className="tactile-btn tactile-btn-light text-xs py-1.5 px-3"
              >
                Create First Wire
              </button>
            </div>
          ) : (
            <div className="space-y-2 max-h-[340px] overflow-y-auto pr-1">
              {audits.slice(0, 10).map((item) => {
                const isDeposit = item.type === 'DEPOSIT';
                const Icon = isDeposit
                  ? ArrowDownLeft
                  : item.type === 'WITHDRAWAL'
                  ? ArrowUpRight
                  : Repeat;
                return (
                  <div
                    key={item.transactionId}
                    className="flex items-center justify-between p-3 rounded-xl border border-[#EFEFED] bg-[#FAFAF8] hover:border-[#DCDCD4] transition-colors"
                  >
                    <div className="flex items-center gap-3 min-w-0">
                      <div
                        className={`w-8 h-8 rounded-lg flex items-center justify-center shrink-0 ${
                          isDeposit
                            ? 'bg-[#EAF4EE] text-[#1E5E43]'
                            : 'bg-white border border-[#E5E5E0] text-[#141619]'
                        }`}
                      >
                        <Icon className="w-4 h-4" />
                      </div>
                      <div className="min-w-0">
                        <div className="text-xs font-semibold text-[#141619] truncate">
                          {item.type}
                        </div>
                        <div className="text-[10px] font-mono text-[#8A8F96] truncate">
                          {item.transactionId} | {item.thread}
                        </div>
                      </div>
                    </div>

                    <div className="text-right shrink-0 pl-2">
                      <div
                        className={`font-mono text-xs font-bold tabular-nums ${
                          isDeposit ? 'text-[#1E5E43]' : 'text-[#141619]'
                        }`}
                      >
                        {isDeposit ? '+' : ''}
                        {formatInr(item.amount)}
                      </div>
                      <div className="text-[10px] font-mono text-[#8A8F96]">{item.durationMs} ms</div>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

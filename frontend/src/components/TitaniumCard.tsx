import { CreditCard, ShieldCheck, Wifi } from 'lucide-react';
import { formatInr } from '../hooks/useBankingEngine';
import type { BankAccount } from '../types/banking';

interface TitaniumCardProps {
  account: BankAccount;
  accounts: BankAccount[];
  onSelectAccount: (id: string) => void;
}

export function TitaniumCard({ account, accounts, onSelectAccount }: TitaniumCardProps) {
  const isSuspended = account.status !== 'ACTIVE';

  return (
    <div className="flex flex-col gap-3 h-full">
      <div className="relative overflow-hidden rounded-2xl bg-[#16191D] text-white p-6 border border-[#2A2F37] shadow-[0_14px_32px_-12px_rgba(15,23,42,0.38)] flex flex-col justify-between min-h-[228px]">
        {/* Subtle brushed hairline accent */}
        <div
          aria-hidden="true"
          className="pointer-events-none absolute -top-24 -right-24 w-64 h-64 rounded-full bg-white/[0.04]"
        />
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-x-0 top-0 h-px bg-white/15"
        />

        <div className="flex items-start justify-between relative z-10">
          <div>
            <div className="flex items-center gap-2">
              <span className="text-sm font-bold tracking-tight text-white">BankCore</span>
              <span className="text-[10px] font-mono uppercase tracking-[0.16em] text-[#9BA3AE] border border-white/15 px-1.5 py-0.5 rounded">
                Treasury
              </span>
            </div>
            <p className="text-[11px] text-[#8E96A0] mt-1">{account.tierLabel || 'Commercial Custody'}</p>
          </div>
          <div className="flex items-center gap-2">
            <span
              className={`inline-flex items-center gap-1.5 text-[10px] font-mono font-semibold px-2 py-0.5 rounded-full border ${
                isSuspended
                  ? 'bg-amber-500/15 text-amber-300 border-amber-400/30'
                  : 'bg-emerald-500/15 text-emerald-300 border-emerald-400/30'
              }`}
            >
              <span className={`w-1.5 h-1.5 rounded-full ${isSuspended ? 'bg-amber-400' : 'bg-emerald-400'}`} />
              {account.status}
            </span>
            <Wifi className="w-4 h-4 text-[#8E96A0] rotate-90" />
          </div>
        </div>

        <div className="flex items-center gap-3 my-4 relative z-10">
          {/* Brushed brass EMV chip */}
          <div className="w-10 h-7 rounded-md bg-[#C8A96B] border border-[#DFC68E]/60 flex items-center justify-center shadow-inner">
            <div className="w-6 h-4 border border-[#806530]/45 rounded-[2px] grid grid-cols-2">
              <div className="border-r border-[#806530]/35" />
            </div>
          </div>
          <div className="flex items-center gap-1.5 text-[11px] font-mono text-[#9BA3AE]">
            <ShieldCheck className="w-3.5 h-3.5 text-emerald-400" />
            <span>Pessimistic Row Lock Ready</span>
          </div>
        </div>

        <div className="flex items-end justify-between relative z-10">
          <div>
            <div className="text-[10px] font-mono uppercase tracking-wider text-[#8E96A0]">
              Available Balance
            </div>
            <div className="text-2xl sm:text-[26px] font-bold font-mono tabular-nums tracking-tight text-white mt-0.5">
              {formatInr(account.balance)}
            </div>
          </div>
          <div className="text-right font-mono">
            <div className="text-xs font-semibold text-white">{account.customer}</div>
            <div className="text-[11px] text-[#8E96A0] mt-0.5 flex items-center justify-end gap-1">
              <CreditCard className="w-3 h-3" />
              <span>{account.id}</span>
            </div>
          </div>
        </div>
      </div>

      {/* Tactile Card Switcher Strip */}
      <div className="flex items-center gap-1.5 overflow-x-auto pb-0.5">
        {accounts.map((acc) => {
          const active = acc.id === account.id;
          return (
            <button
              key={acc.id}
              type="button"
              onClick={() => onSelectAccount(acc.id)}
              className={`px-2.5 py-1.5 rounded-lg text-[11px] font-mono font-medium shrink-0 border transition-all cursor-pointer ${
                active
                  ? 'bg-[#171A1E] text-white border-[#0B0D0F] shadow-sm'
                  : 'bg-white text-[#5C6168] border-[#E5E5E0] hover:border-[#CECEC7] hover:text-[#141619]'
              }`}
            >
              {acc.id}
            </button>
          );
        })}
      </div>
    </div>
  );
}

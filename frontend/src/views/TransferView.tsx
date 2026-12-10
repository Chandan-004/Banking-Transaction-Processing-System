import { useMemo, useState } from 'react';
import { ArrowRight, CheckCircle2, Copy, Lock, RefreshCw, ShieldAlert } from 'lucide-react';
import { LifecyclePipeline } from '../components/LifecyclePipeline';
import { formatInr, generateTxId, type PipelineVisualState } from '../hooks/useBankingEngine';
import type { BankAccount, TransactionOutcome, TransactionType } from '../types/banking';

interface TransferViewProps {
  accounts: BankAccount[];
  pipeline: PipelineVisualState;
  lastCommittedTxId: string | null;
  onExecute: (params: {
    transactionId: string;
    type: TransactionType;
    sourceAccount: string;
    destinationAccount: string | null;
    amount: number;
  }) => Promise<{ ok: boolean; status: TransactionOutcome }>;
}

const PRESET_AMOUNTS = [500, 2500, 5000, 10000, 25000];

export function TransferView({
  accounts,
  pipeline,
  lastCommittedTxId,
  onExecute,
}: TransferViewProps) {
  const [opType, setOpType] = useState<TransactionType>('TRANSFER');
  const [txId, setTxId] = useState<string>(() => generateTxId('TRANSFER'));
  const [sourceAccount, setSourceAccount] = useState<string>('ACC1001');
  const [destAccount, setDestAccount] = useState<string>('ACC1002');
  const [amountInput, setAmountInput] = useState<string>('5000');
  const [submitting, setSubmitting] = useState(false);

  const selectedSource = accounts.find((a) => a.id === sourceAccount);

  const lockOrder = useMemo(() => {
    if (opType !== 'TRANSFER') return [sourceAccount];
    return sourceAccount.localeCompare(destAccount) <= 0
      ? [sourceAccount, destAccount]
      : [destAccount, sourceAccount];
  }, [destAccount, opType, sourceAccount]);

  const handleOpChange = (nextType: TransactionType) => {
    setOpType(nextType);
    setTxId(generateTxId(nextType));
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    try {
      const res = await onExecute({
        transactionId: txId,
        type: opType,
        sourceAccount,
        destinationAccount: opType === 'TRANSFER' ? destAccount : null,
        amount: parseFloat(amountInput),
      });
      if (res.ok) {
        setTxId(generateTxId(opType));
      }
    } finally {
      setSubmitting(false);
    }
  };

  const handleReplayDuplicate = () => {
    if (lastCommittedTxId) {
      setTxId(lastCommittedTxId);
    }
  };

  return (
    <div className="space-y-6 animate-view-enter">
      <LifecyclePipeline pipeline={pipeline} />

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        {/* Left: Electronic Wire & Idempotency Terminal */}
        <form onSubmit={handleSubmit} className="lg:col-span-7 surface-card p-6 space-y-5">
          <div className="flex flex-wrap items-center justify-between gap-2 pb-4 border-b border-[#E5E5E0]">
            <div>
              <span className="text-[10px] font-mono uppercase tracking-[0.14em] text-[#5C6168] font-semibold">
                Payment Order
              </span>
              <h2 className="text-base font-bold text-[#141619]">Wire & Idempotency Terminal</h2>
            </div>
            <span className="text-[11px] font-mono font-semibold text-[#1E5E43] bg-[#EAF4EE] px-2.5 py-0.5 rounded-full border border-[#BBDCC7]">
              2PC Atomic Lock
            </span>
          </div>

          {/* Operation Segmented Switch */}
          <div>
            <label className="block text-[11px] font-mono font-semibold text-[#5C6168] mb-2">
              OPERATION TYPE
            </label>
            <div className="grid grid-cols-3 gap-1.5 p-1 rounded-xl bg-[#EFEFED] border border-[#E2E2DA]">
              {(['TRANSFER', 'DEPOSIT', 'WITHDRAWAL'] as TransactionType[]).map((type) => {
                const active = opType === type;
                return (
                  <button
                    key={type}
                    type="button"
                    onClick={() => handleOpChange(type)}
                    className={`py-2 px-3 rounded-lg text-xs font-semibold transition-all cursor-pointer ${
                      active
                        ? 'bg-white text-[#141619] shadow-sm border border-[#D3D3CB]'
                        : 'text-[#5C6168] hover:text-[#141619]'
                    }`}
                  >
                    {type === 'TRANSFER' ? 'Account Transfer' : type === 'DEPOSIT' ? 'Deposit' : 'Withdrawal'}
                  </button>
                );
              })}
            </div>
          </div>

          {/* Idempotency Key */}
          <div>
            <div className="flex flex-wrap items-center justify-between gap-2 mb-1.5">
              <label htmlFor="tx-id-input" className="text-[11px] font-mono font-semibold text-[#5C6168]">
                IDEMPOTENCY KEY (TRANSACTION ID)
              </label>
              <div className="flex items-center gap-1.5">
                <button
                  type="button"
                  onClick={() => setTxId(generateTxId(opType))}
                  className="keycap cursor-pointer gap-1"
                >
                  <RefreshCw className="w-2.5 h-2.5" />
                  <span>New ID</span>
                </button>
                <button
                  type="button"
                  disabled={!lastCommittedTxId}
                  onClick={handleReplayDuplicate}
                  className="keycap cursor-pointer gap-1 !text-[#9A5B13] disabled:opacity-45"
                  title="Reload last committed ID to verify duplicate rejection"
                >
                  <Copy className="w-2.5 h-2.5" />
                  <span>Replay Last ID</span>
                </button>
              </div>
            </div>
            <input
              id="tx-id-input"
              type="text"
              value={txId}
              onChange={(e) => setTxId(e.target.value)}
              className="field-input font-mono text-xs font-semibold"
              placeholder="TXN-TRF-123456-7890"
            />
          </div>

          {/* Account Selectors */}
          <div className={`grid grid-cols-1 ${opType === 'TRANSFER' ? 'sm:grid-cols-2' : ''} gap-4`}>
            <div>
              <label htmlFor="src-select" className="block text-[11px] font-mono font-semibold text-[#5C6168] mb-1.5">
                {opType === 'DEPOSIT' ? 'DESTINATION ACCOUNT (CREDIT)' : 'SOURCE ACCOUNT (DEBIT)'}
              </label>
              <select
                id="src-select"
                value={sourceAccount}
                onChange={(e) => setSourceAccount(e.target.value)}
                className="field-input font-mono text-xs"
              >
                {accounts.map((acc) => (
                  <option key={acc.id} value={acc.id}>
                    {acc.id} ({acc.customer}) : {formatInr(acc.balance)} [{acc.status}]
                  </option>
                ))}
              </select>
            </div>

            {opType === 'TRANSFER' && (
              <div>
                <label htmlFor="dst-select" className="block text-[11px] font-mono font-semibold text-[#5C6168] mb-1.5">
                  BENEFICIARY ACCOUNT (CREDIT)
                </label>
                <select
                  id="dst-select"
                  value={destAccount}
                  onChange={(e) => setDestAccount(e.target.value)}
                  className="field-input font-mono text-xs"
                >
                  {accounts.map((acc) => (
                    <option key={acc.id} value={acc.id}>
                      {acc.id} ({acc.customer}) : {formatInr(acc.balance)} [{acc.status}]
                    </option>
                  ))}
                </select>
              </div>
            )}
          </div>

          {/* Quick Beneficiary Pills for Transfer */}
          {opType === 'TRANSFER' && (
            <div>
              <div className="text-[10px] font-mono font-semibold uppercase text-[#8A8F96] mb-2">
                Quick Beneficiary Select
              </div>
              <div className="grid grid-cols-2 sm:grid-cols-4 gap-2">
                {accounts
                  .filter((a) => a.id !== sourceAccount)
                  .slice(0, 4)
                  .map((acc) => {
                    const selected = destAccount === acc.id;
                    return (
                      <button
                        key={acc.id}
                        type="button"
                        onClick={() => setDestAccount(acc.id)}
                        className={`p-2.5 rounded-xl border text-left transition-all cursor-pointer ${
                          selected
                            ? 'bg-[#EAF4EE] border-[#1E5E43]/40 text-[#141619]'
                            : 'bg-[#FAFAF8] border-[#E5E5E0] hover:border-[#CECEC7]'
                        }`}
                      >
                        <div className="text-xs font-semibold truncate">{acc.customer}</div>
                        <div className="text-[10px] font-mono text-[#5C6168] mt-0.5">{acc.id}</div>
                      </button>
                    );
                  })}
              </div>
            </div>
          )}

          {/* Amount Input + Chips */}
          <div>
            <div className="flex items-center justify-between mb-1.5">
              <label htmlFor="amount-input" className="text-[11px] font-mono font-semibold text-[#5C6168]">
                AMOUNT (INR)
              </label>
              {selectedSource && (
                <span className="text-[11px] font-mono text-[#5C6168]">
                  Available: <strong className="text-[#141619]">{formatInr(selectedSource.balance)}</strong>
                </span>
              )}
            </div>
            <div className="relative">
              <span className="absolute left-3 top-1/2 -translate-y-1/2 text-xs font-mono font-bold text-[#8A8F96]">
                Rs.
              </span>
              <input
                id="amount-input"
                type="number"
                step="0.01"
                value={amountInput}
                onChange={(e) => setAmountInput(e.target.value)}
                className="field-input font-mono text-base font-bold tabular-nums !pl-10"
              />
            </div>

            <div className="flex flex-wrap items-center gap-1.5 mt-2.5">
              {PRESET_AMOUNTS.map((val) => (
                <button
                  key={val}
                  type="button"
                  onClick={() => setAmountInput(String(val))}
                  className="keycap cursor-pointer"
                >
                  +Rs. {val.toLocaleString('en-IN')}
                </button>
              ))}
              <button
                type="button"
                onClick={() => setAmountInput('999999')}
                className="keycap cursor-pointer !text-[#A62626]"
                title="Test insufficient balance rollback"
              >
                Test Overdraft (9,99,999)
              </button>
            </div>
          </div>

          <div className="pt-2 border-t border-[#E5E5E0]">
            <button
              type="submit"
              disabled={submitting}
              className="tactile-btn tactile-btn-dark w-full py-2.5 text-sm"
            >
              <CheckCircle2 className="w-4 h-4 text-emerald-400" />
              <span>{submitting ? 'Executing 7-Step Lifecycle...' : 'Commit Atomic Transaction'}</span>
            </button>
          </div>
        </form>

        {/* Right: Deterministic Lock Preview & Safety Inspector */}
        <div className="lg:col-span-5 space-y-5">
          <div className="surface-card p-5 space-y-4">
            <div className="flex items-center gap-2 text-sm font-bold text-[#141619]">
              <Lock className="w-4 h-4 text-[#1E5E43]" />
              <span>Deterministic Lock Order Preview</span>
            </div>
            <p className="text-xs text-[#5C6168] leading-relaxed">
              Both in-memory <code className="font-mono text-[#141619]">AccountLockManager</code> and
              SQL <code className="font-mono text-[#141619]">SELECT ... FOR UPDATE</code> sort account
              identifiers lexicographically before acquiring locks, eliminating circular deadlocks.
            </p>

            <div className="p-3.5 rounded-xl bg-[#FAFAF8] border border-[#E5E5E0] space-y-2">
              {lockOrder.map((id, idx) => (
                <div key={`${id}-${idx}`} className="flex items-center justify-between text-xs font-mono">
                  <span className="text-[#5C6168]">Lock #{idx + 1}</span>
                  <span className="font-bold text-[#141619] bg-white px-2 py-0.5 rounded border border-[#E5E5E0]">
                    {id}
                  </span>
                </div>
              ))}
            </div>
          </div>

          <div className="surface-card p-5 space-y-3 bg-[#16191D] text-white border-[#2A2F37]">
            <div className="flex items-center gap-2 text-sm font-bold">
              <ShieldAlert className="w-4 h-4 text-amber-400" />
              <span>Interactive Verification Scenarios</span>
            </div>
            <div className="space-y-2.5 text-xs text-[#B6BDC6]">
              <div className="p-3 rounded-xl bg-white/[0.04] border border-white/10">
                <div className="font-semibold text-white flex items-center justify-between">
                  <span>1. Idempotency Double-Spend Guard</span>
                  <ArrowRight className="w-3.5 h-3.5 text-emerald-400" />
                </div>
                <p className="text-[11px] text-[#8E96A0] mt-1">
                  Commit a wire, click Replay Last ID, and submit again. Gate 3 blocks the duplicate with zero balance impact.
                </p>
              </div>
              <div className="p-3 rounded-xl bg-white/[0.04] border border-white/10">
                <div className="font-semibold text-white flex items-center justify-between">
                  <span>2. Autonomous Failure Rollback</span>
                  <ArrowRight className="w-3.5 h-3.5 text-rose-400" />
                </div>
                <p className="text-[11px] text-[#8E96A0] mt-1">
                  Click Test Overdraft or select ACC9999 (SUSPENDED). Connection rolls back cleanly and audits failure separately.
                </p>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}

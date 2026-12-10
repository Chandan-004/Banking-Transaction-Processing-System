import { useState } from 'react';
import { CheckCircle2, Database, Gauge, Layers, Play } from 'lucide-react';
import { formatInr } from '../hooks/useBankingEngine';
import type { SqlOptimizationReport } from '../types/banking';

interface SqlOptimizationViewProps {
  report: SqlOptimizationReport | null;
  onInspect: () => Promise<SqlOptimizationReport>;
}

const INDEX_CATALOG = [
  { name: 'idx_account_customer', table: 'account', columns: '(customer_id)' },
  { name: 'idx_account_status_balance', table: 'account', columns: '(status, balance)' },
  { name: 'idx_txn_source_created', table: 'transaction', columns: '(source_account_id, created_at DESC)' },
  { name: 'idx_txn_dest_created', table: 'transaction', columns: '(destination_account_id, created_at DESC)' },
  { name: 'idx_txn_status_created', table: 'transaction', columns: '(status, created_at DESC)' },
  { name: 'idx_txn_type_created', table: 'transaction', columns: '(transaction_type, created_at DESC)' },
  { name: 'idx_audit_txid', table: 'transaction_audit', columns: '(transaction_id)' },
  { name: 'idx_audit_thread_time', table: 'transaction_audit', columns: '(execution_thread, audited_at DESC)' },
  { name: 'idx_failed_txn_txid', table: 'failed_transaction', columns: '(transaction_id)' },
  { name: 'idx_failed_txn_category', table: 'failed_transaction', columns: '(error_category, failed_at DESC)' },
];

export function SqlOptimizationView({ report, onInspect }: SqlOptimizationViewProps) {
  const [loading, setLoading] = useState(false);

  const handleRun = async () => {
    setLoading(true);
    try {
      await onInspect();
    } finally {
      setLoading(false);
    }
  };

  const speedup =
    report && report.optimizedUnionAllMs > 0
      ? (report.unoptimizedOrMs / report.optimizedUnionAllMs).toFixed(2)
      : null;

  return (
    <div className="space-y-6 animate-view-enter">
      {/* Header + Action */}
      <div className="surface-card p-6 space-y-5">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 pb-4 border-b border-[#E5E5E0]">
          <div>
            <span className="text-[10px] font-mono uppercase tracking-[0.14em] text-[#1E5E43] font-semibold">
              Plain JDBC & Index Tuning
            </span>
            <h2 className="text-base font-bold text-[#141619] mt-0.5">
              SQL Query Optimization & Live EXPLAIN Analyzer
            </h2>
            <p className="text-xs text-[#5C6168] mt-0.5">
              Rewrites full-table OR predicates into dual index-backed UNION ALL range scans with LIMIT pushdown.
            </p>
          </div>

          <button
            type="button"
            disabled={loading}
            onClick={handleRun}
            className="tactile-btn tactile-btn-dark shrink-0"
          >
            <Play className="w-3.5 h-3.5 text-emerald-400" />
            <span>{loading ? 'Running EXPLAIN...' : 'Inspect EXPLAIN & Timings'}</span>
          </button>
        </div>

        {/* Latency Comparison Cards */}
        <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
          <div className="p-4 rounded-xl bg-[#FAFAF8] border border-[#E5E5E0]">
            <div className="text-[10px] font-mono font-semibold text-[#8A8F96]">
              BEFORE: NAIVE OR PREDICATE
            </div>
            <div className="text-2xl font-bold font-mono tabular-nums text-[#A62626] mt-1">
              {report ? `${report.unoptimizedOrMs.toFixed(3)} ms` : 'Pending run'}
            </div>
            <div className="text-[11px] text-[#5C6168] mt-1">
              Disables single-column composite index range scan
            </div>
          </div>

          <div className="p-4 rounded-xl bg-[#EAF4EE]/60 border border-[#BBDCC7]">
            <div className="text-[10px] font-mono font-semibold text-[#1E5E43]">
              AFTER: UNION ALL + INDEX PUSHDOWN
            </div>
            <div className="text-2xl font-bold font-mono tabular-nums text-[#1E5E43] mt-1">
              {report ? `${report.optimizedUnionAllMs.toFixed(3)} ms` : 'Pending run'}
            </div>
            <div className="text-[11px] text-[#1E5E43]/80 mt-1">
              {speedup ? `${speedup}x faster via idx_txn_source_created & dest` : 'Uses per-branch composite index scans'}
            </div>
          </div>

          <div className="p-4 rounded-xl bg-[#FAFAF8] border border-[#E5E5E0]">
            <div className="text-[10px] font-mono font-semibold text-[#8A8F96]">
              JDBC & HIKARICP TUNING
            </div>
            <div className="text-2xl font-bold font-mono tabular-nums text-[#141619] mt-1">
              10 Indexes
            </div>
            <div className="text-[11px] text-[#5C6168] mt-1 flex items-center gap-1">
              <Gauge className="w-3.5 h-3.5 text-[#1E5E43]" />
              <span>prepStmtCacheSize=250, rewriteBatched=true</span>
            </div>
          </div>
        </div>

        {/* Side-by-Side SQL Comparison */}
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
          <div className="rounded-xl border border-[#E5E5E0] overflow-hidden">
            <div className="px-3.5 py-2 bg-[#FCEEEE]/60 border-b border-[#F2C6C6] flex items-center justify-between text-[11px] font-mono font-semibold text-[#A62626]">
              <span>Unoptimized Query (Full Scan Risk)</span>
              <span>OR Predicate</span>
            </div>
            <pre className="p-3.5 bg-[#16191D] text-[#D8DEE9] text-[11px] font-mono overflow-x-auto leading-relaxed">
{`SELECT transaction_id, source_account_id,
       destination_account_id, amount, created_at
FROM transaction
WHERE source_account_id = ?
   OR destination_account_id = ?
ORDER BY created_at DESC, transaction_id DESC
LIMIT 50;`}
            </pre>
          </div>

          <div className="rounded-xl border border-[#E5E5E0] overflow-hidden">
            <div className="px-3.5 py-2 bg-[#EAF4EE] border-b border-[#BBDCC7] flex items-center justify-between text-[11px] font-mono font-semibold text-[#1E5E43]">
              <span>Optimized Query (Index Range Scan)</span>
              <span>UNION ALL</span>
            </div>
            <pre className="p-3.5 bg-[#16191D] text-[#D8DEE9] text-[11px] font-mono overflow-x-auto leading-relaxed">
{`SELECT * FROM (
  (SELECT ... FROM transaction WHERE source_account_id = ?
   ORDER BY created_at DESC, transaction_id DESC LIMIT 50)
  UNION ALL
  (SELECT ... FROM transaction WHERE destination_account_id = ?
   ORDER BY created_at DESC, transaction_id DESC LIMIT 50)
) AS combined_stmt
ORDER BY created_at DESC, transaction_id DESC LIMIT 50;`}
            </pre>
          </div>
        </div>

        {/* Live EXPLAIN Output */}
        {report && (
          <div className="mac-shell">
            <div className="mac-bar">
              <div className="flex items-center gap-1.5">
                <span className="w-2.5 h-2.5 rounded-full bg-[#FF5F56]" />
                <span className="w-2.5 h-2.5 rounded-full bg-[#FFBD2E]" />
                <span className="w-2.5 h-2.5 rounded-full bg-[#27C93F]" />
              </div>
              <span className="text-[11px] font-mono text-[#5C6168]">EXPLAIN EXECUTION PLAN</span>
              <span className="text-[10px] font-mono font-semibold text-[#1E5E43] bg-[#EAF4EE] px-2 py-0.5 rounded border border-[#BBDCC7]">
                INDEX VERIFIED
              </span>
            </div>
            <pre className="p-4 bg-[#141619] text-[#A7F3D0] text-[11px] font-mono overflow-x-auto leading-relaxed max-h-64">
              {report.explainPlan.join('\n')}
            </pre>
          </div>
        )}
      </div>

      {/* Volume Summary + Composite Index Inventory */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        <div className="lg:col-span-5 surface-card p-5 space-y-3">
          <div className="flex items-center gap-2 text-sm font-bold text-[#141619]">
            <Database className="w-4 h-4 text-[#1E5E43]" />
            <span>Volume Summary (ReportingDAO)</span>
          </div>

          {!report || report.volumeSummary.length === 0 ? (
            <p className="text-xs text-[#8A8F96] py-6 text-center">
              Click Inspect EXPLAIN & Timings to load live aggregations.
            </p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse text-xs font-mono">
                <thead>
                  <tr className="border-b border-[#E5E5E0] text-[10px] text-[#8A8F96]">
                    <th className="py-2 px-2">Type</th>
                    <th className="py-2 px-2">Status</th>
                    <th className="py-2 px-2 text-right">Count</th>
                    <th className="py-2 px-2 text-right">Volume</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#EFEFED] tabular-nums">
                  {report.volumeSummary.map((row, idx) => (
                    <tr key={`${row.type}-${row.status}-${idx}`}>
                      <td className="py-2 px-2 font-semibold">{row.type}</td>
                      <td className="py-2 px-2 text-[#1E5E43]">{row.status}</td>
                      <td className="py-2 px-2 text-right">{row.count.toLocaleString()}</td>
                      <td className="py-2 px-2 text-right font-semibold">{formatInr(row.amount)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>

        <div className="lg:col-span-7 surface-card p-5 space-y-3">
          <div className="flex items-center gap-2 text-sm font-bold text-[#141619]">
            <Layers className="w-4 h-4 text-[#1E5E43]" />
            <span>Schema Composite & Covering Indexes (10)</span>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
            {INDEX_CATALOG.map((idx) => (
              <div
                key={idx.name}
                className="p-2.5 rounded-lg bg-[#FAFAF8] border border-[#E5E5E0] flex items-start justify-between gap-2 text-xs font-mono"
              >
                <div className="min-w-0">
                  <div className="font-semibold text-[#141619] truncate">{idx.name}</div>
                  <div className="text-[10px] text-[#5C6168] truncate">
                    {idx.table} {idx.columns}
                  </div>
                </div>
                <CheckCircle2 className="w-3.5 h-3.5 text-[#1E5E43] shrink-0 mt-0.5" />
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}

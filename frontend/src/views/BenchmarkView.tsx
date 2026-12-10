import { useState } from 'react';
import { BarChart3, CheckCircle2, Cpu, Play, ShieldAlert, Zap } from 'lucide-react';
import { ThroughputChart } from '../components/ThroughputChart';
import { formatInr } from '../hooks/useBankingEngine';
import type { BenchmarkTierResult, RaceTestResult, ThreadStat } from '../types/banking';

interface BenchmarkViewProps {
  suiteResults: BenchmarkTierResult[];
  lastSingleBenchmark: BenchmarkTierResult | null;
  raceResult: RaceTestResult | null;
  threadStats: ThreadStat[];
  onRunRace: () => Promise<RaceTestResult>;
  onRunSingle: (workers: number, count: number) => Promise<BenchmarkTierResult>;
  onRunSuite: (count: number) => Promise<BenchmarkTierResult[]>;
}

export function BenchmarkView({
  suiteResults,
  lastSingleBenchmark,
  raceResult,
  threadStats,
  onRunRace,
  onRunSingle,
  onRunSuite,
}: BenchmarkViewProps) {
  const [workers, setWorkers] = useState(5);
  const [batchCount, setBatchCount] = useState(50000);
  const [runningSingle, setRunningSingle] = useState(false);
  const [runningSuite, setRunningSuite] = useState(false);
  const [runningRace, setRunningRace] = useState(false);

  const handleSingle = async () => {
    setRunningSingle(true);
    try {
      await onRunSingle(workers, batchCount);
    } finally {
      setRunningSingle(false);
    }
  };

  const handleSuite = async () => {
    setRunningSuite(true);
    try {
      await onRunSuite(batchCount);
    } finally {
      setRunningSuite(false);
    }
  };

  const handleRace = async () => {
    setRunningRace(true);
    try {
      await onRunRace();
    } finally {
      setRunningRace(false);
    }
  };

  const busy = runningSingle || runningSuite;

  return (
    <div className="space-y-6 animate-view-enter">
      {/* Mandatory Race Condition Attack Lab */}
      <div className="surface-card p-6 border-[#E5C98B] bg-[#FDFBF6] space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <span className="inline-flex items-center gap-1.5 text-[10px] font-mono font-bold uppercase px-2 py-0.5 rounded-full bg-[#FDF5E7] text-[#9A5B13] border border-[#F2D5A5]">
              <ShieldAlert className="w-3 h-3" />
              Mandatory Concurrency Test
            </span>
            <h2 className="text-base font-bold text-[#141619] mt-1.5">
              Simultaneous Withdrawal Race Lab (ACC_MANDATORY : Rs. 10,000)
            </h2>
            <p className="text-xs text-[#5C6168] mt-0.5">
              Fires Rs. 7,000 and Rs. 5,000 withdrawals on two CountDownLatch-synchronized threads at the exact same microsecond.
            </p>
          </div>

          <button
            type="button"
            disabled={runningRace}
            onClick={handleRace}
            className="tactile-btn tactile-btn-dark shrink-0"
          >
            <Play className="w-3.5 h-3.5 text-amber-400" />
            <span>{runningRace ? 'Racing 2 Threads...' : 'Execute Race Test'}</span>
          </button>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-3 text-xs font-mono">
          <div className="p-3.5 rounded-xl bg-white border border-[#E5E5E0]">
            <div className="text-[10px] text-[#8A8F96]">WORKER 1 (Rs. 7,000)</div>
            <div className="font-bold text-[#141619] mt-1">
              {raceResult ? `${raceResult.tx1Id} : ${raceResult.worker1Status}` : 'Ready to race'}
            </div>
          </div>
          <div className="p-3.5 rounded-xl bg-white border border-[#E5E5E0]">
            <div className="text-[10px] text-[#8A8F96]">WORKER 2 (Rs. 5,000)</div>
            <div className="font-bold text-[#141619] mt-1">
              {raceResult ? `${raceResult.tx2Id} : ${raceResult.worker2Status}` : 'Ready to race'}
            </div>
          </div>
          <div className="p-3.5 rounded-xl bg-white border border-[#E5E5E0]">
            <div className="text-[10px] text-[#8A8F96]">FINAL BALANCE INVARIANT</div>
            <div className="font-bold text-[#1E5E43] mt-1 tabular-nums">
              {raceResult ? `${formatInr(raceResult.finalBalance)} (>= 0)` : 'Expected: Rs. 3,000.00 or Rs. 5,000.00'}
            </div>
          </div>
        </div>
      </div>

      {/* 50,000-Transaction ExecutorService Scaling Benchmark */}
      <div className="surface-card p-6 space-y-6">
        <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-4 pb-4 border-b border-[#E5E5E0]">
          <div>
            <span className="text-[10px] font-mono uppercase tracking-[0.14em] text-[#1E5E43] font-semibold">
              Bounded ThreadPoolExecutor
            </span>
            <h2 className="text-base font-bold text-[#141619] mt-0.5">
              50,000-Transaction Throughput & Scaling Benchmark
            </h2>
            <p className="text-xs text-[#5C6168] mt-0.5">
              Measures TPS, latency percentiles, and exact total-balance conservation across 1, 5, 10, and 20 worker threads.
            </p>
          </div>

          <div className="flex flex-wrap items-end gap-3">
            <div>
              <label htmlFor="bench-workers" className="block text-[10px] font-mono font-semibold text-[#5C6168] mb-1">
                SINGLE RUN THREADS
              </label>
              <select
                id="bench-workers"
                value={workers}
                onChange={(e) => setWorkers(Number(e.target.value))}
                className="field-input font-mono text-xs !py-1.5"
              >
                <option value={1}>1 Thread</option>
                <option value={5}>5 Threads</option>
                <option value={10}>10 Threads</option>
                <option value={20}>20 Threads</option>
              </select>
            </div>

            <div>
              <label htmlFor="bench-count" className="block text-[10px] font-mono font-semibold text-[#5C6168] mb-1">
                WORKLOAD VOLUME
              </label>
              <select
                id="bench-count"
                value={batchCount}
                onChange={(e) => setBatchCount(Number(e.target.value))}
                className="field-input font-mono text-xs !py-1.5"
              >
                <option value={100}>100 Txns</option>
                <option value={1000}>1,000 Txns</option>
                <option value={10000}>10,000 Txns</option>
                <option value={50000}>50,000 Txns</option>
              </select>
            </div>

            <button
              type="button"
              disabled={busy}
              onClick={handleSingle}
              className="tactile-btn tactile-btn-light"
            >
              <Zap className="w-3.5 h-3.5 text-[#1E5E43]" />
              <span>{runningSingle ? 'Running...' : 'Run Single Tier'}</span>
            </button>

            <button
              type="button"
              disabled={busy}
              onClick={handleSuite}
              className="tactile-btn tactile-btn-reserve"
            >
              <BarChart3 className="w-3.5 h-3.5" />
              <span>{runningSuite ? 'Running 4 Tiers...' : 'Run 1 / 5 / 10 / 20 Suite'}</span>
            </button>
          </div>
        </div>

        {/* Last Single Run Highlight */}
        {lastSingleBenchmark && (
          <div className="grid grid-cols-2 sm:grid-cols-5 gap-3">
            <div className="p-3 rounded-xl bg-[#FAFAF8] border border-[#E5E5E0]">
              <div className="text-[10px] font-mono text-[#8A8F96]">WORKERS</div>
              <div className="text-lg font-bold font-mono tabular-nums text-[#141619] mt-0.5">
                {lastSingleBenchmark.threads} Threads
              </div>
            </div>
            <div className="p-3 rounded-xl bg-[#FAFAF8] border border-[#E5E5E0]">
              <div className="text-[10px] font-mono text-[#8A8F96]">THROUGHPUT</div>
              <div className="text-lg font-bold font-mono tabular-nums text-[#1E5E43] mt-0.5">
                {Math.round(lastSingleBenchmark.tps).toLocaleString()} TPS
              </div>
            </div>
            <div className="p-3 rounded-xl bg-[#FAFAF8] border border-[#E5E5E0]">
              <div className="text-[10px] font-mono text-[#8A8F96]">ELAPSED</div>
              <div className="text-lg font-bold font-mono tabular-nums text-[#141619] mt-0.5">
                {lastSingleBenchmark.durationMs.toLocaleString()} ms
              </div>
            </div>
            <div className="p-3 rounded-xl bg-[#FAFAF8] border border-[#E5E5E0]">
              <div className="text-[10px] font-mono text-[#8A8F96]">AVG / P95</div>
              <div className="text-sm font-bold font-mono tabular-nums text-[#141619] mt-1">
                {lastSingleBenchmark.avgLatencyMs.toFixed(2)} / {lastSingleBenchmark.p95LatencyMs.toFixed(2)} ms
              </div>
            </div>
            <div className="p-3 rounded-xl bg-[#FAFAF8] border border-[#E5E5E0]">
              <div className="text-[10px] font-mono text-[#8A8F96]">BALANCE INVARIANT</div>
              <div className="text-sm font-bold font-mono text-[#1E5E43] mt-1 flex items-center gap-1">
                <CheckCircle2 className="w-4 h-4" />
                <span>{lastSingleBenchmark.invariantVerified ? 'PASS' : 'FAIL'}</span>
              </div>
            </div>
          </div>
        )}

        {/* Scaling Chart + Comparison Table */}
        {suiteResults.length > 0 && (
          <div className="space-y-4">
            <ThroughputChart tiers={suiteResults} />

            <div className="overflow-x-auto border border-[#E5E5E0] rounded-xl">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-[#E5E5E0] text-[10px] font-mono uppercase text-[#8A8F96] bg-[#FAFAF8]">
                    <th className="py-2.5 px-3">Threads</th>
                    <th className="py-2.5 px-3">Total Txns</th>
                    <th className="py-2.5 px-3">Committed</th>
                    <th className="py-2.5 px-3">Time (ms)</th>
                    <th className="py-2.5 px-3">Throughput</th>
                    <th className="py-2.5 px-3">Avg / P95 / P99 (ms)</th>
                    <th className="py-2.5 px-3 text-center">Invariant</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#EFEFED] text-xs font-mono tabular-nums">
                  {suiteResults.map((row) => (
                    <tr key={row.threads} className="hover:bg-[#FAFAF8]">
                      <td className="py-2.5 px-3 font-bold text-[#141619]">
                        {row.threads} {row.threads === 1 ? 'Thread' : 'Threads'}
                      </td>
                      <td className="py-2.5 px-3">{row.total.toLocaleString()}</td>
                      <td className="py-2.5 px-3 text-[#1E5E43] font-semibold">
                        {row.success.toLocaleString()}
                      </td>
                      <td className="py-2.5 px-3">{row.durationMs.toLocaleString()}</td>
                      <td className="py-2.5 px-3 font-bold text-[#141619]">
                        {Math.round(row.tps).toLocaleString()} TPS
                      </td>
                      <td className="py-2.5 px-3 text-[#5C6168]">
                        {row.avgLatencyMs.toFixed(3)} / {row.p95LatencyMs.toFixed(3)} / {row.p99LatencyMs.toFixed(3)}
                      </td>
                      <td className="py-2.5 px-3 text-center">
                        <span className="inline-flex px-2 py-0.5 rounded-full text-[10px] font-semibold bg-[#EAF4EE] text-[#1E5E43] border border-[#BBDCC7]">
                          {row.invariantVerified ? 'PASS' : 'FAIL'}
                        </span>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}

        {/* Active Worker Thread Telemetry */}
        <div>
          <div className="flex items-center justify-between mb-2.5">
            <span className="text-[11px] font-mono font-semibold text-[#5C6168] uppercase">
              Named Worker Thread Telemetry (CustomThreadFactory)
            </span>
            <span className="text-[11px] font-mono text-[#8A8F96] flex items-center gap-1">
              <Cpu className="w-3.5 h-3.5" />
              txn-worker-1..{workers}
            </span>
          </div>

          <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-5 gap-2.5">
            {Array.from({ length: Math.max(workers, 5) }, (_, idx) => {
              const name = `txn-worker-${idx + 1}`;
              const stat = threadStats.find((s) => s.thread === name);
              return (
                <div
                  key={name}
                  className="p-2.5 rounded-xl border border-[#E5E5E0] bg-[#FAFAF8] flex items-center justify-between text-xs font-mono"
                >
                  <div>
                    <div className="font-semibold text-[#141619]">{name}</div>
                    <div className="text-[10px] text-[#8A8F96]">
                      {stat ? `${stat.count.toLocaleString()} ops` : 'Standby'}
                    </div>
                  </div>
                  <span
                    className={`w-2 h-2 rounded-full ${
                      busy ? 'bg-emerald-500 animate-pulse' : stat ? 'bg-[#1E5E43]' : 'bg-[#CECEC7]'
                    }`}
                  />
                </div>
              );
            })}
          </div>
        </div>
      </div>
    </div>
  );
}

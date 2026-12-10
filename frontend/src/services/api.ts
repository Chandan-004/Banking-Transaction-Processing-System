import type {
  AuditFeedResponse,
  BankAccount,
  BenchmarkTierResult,
  EngineStatus,
  RaceTestResult,
  SqlOptimizationReport,
  TransactionResponse,
  TransactionType,
} from '../types/banking';

const API_BASE = import.meta.env.VITE_API_BASE || 'http://localhost:8080';

async function requestJson<T>(path: string, init?: RequestInit): Promise<T> {
  const controller = new AbortController();
  const timeout = window.setTimeout(() => controller.abort(), 120000);
  try {
    const res = await fetch(`${API_BASE}${path}`, {
      ...init,
      signal: controller.signal,
    });
    const text = await res.text();
    const parsed = text ? JSON.parse(text) : {};
    if (!res.ok && !parsed.transactionId) {
      throw new Error(parsed.error || `HTTP ${res.status}`);
    }
    return parsed as T;
  } finally {
    window.clearTimeout(timeout);
  }
}

export const bankingApi = {
  getStatus: () => requestJson<EngineStatus>('/api/status'),

  getAccounts: () => requestJson<BankAccount[]>('/api/accounts'),

  submitTransaction: (payload: {
    transactionId: string;
    sourceAccount: string;
    destinationAccount: string | null;
    amount: string;
    type: TransactionType;
  }) =>
    requestJson<TransactionResponse>('/api/transactions', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    }),

  runSingleBenchmark: (workers: number, count: number) =>
    requestJson<BenchmarkTierResult>('/api/benchmark', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ workers, count, mode: 'single' }),
    }),

  runScalingSuite: (count: number) =>
    requestJson<{ mode: string; tiers: BenchmarkTierResult[] }>('/api/benchmark', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ count, mode: 'suite' }),
    }),

  runRaceAttack: () =>
    requestJson<RaceTestResult>('/api/race', {
      method: 'POST',
    }),

  inspectSqlOptimization: () =>
    requestJson<SqlOptimizationReport>('/api/sql-optimization'),

  getAuditFeed: () => requestJson<AuditFeedResponse>('/api/audit-feed'),
};

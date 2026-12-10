export type AccountStatus = 'ACTIVE' | 'SUSPENDED' | 'CLOSED';

export type TransactionType = 'TRANSFER' | 'DEPOSIT' | 'WITHDRAWAL';

export type TransactionOutcome = 'SUCCESS' | 'FAILED' | 'REJECTED';

export type NavTab = 'overview' | 'transfer' | 'benchmark' | 'sql' | 'logs';

export interface BankAccount {
  id: string;
  customer: string;
  balance: number;
  currency: string;
  status: AccountStatus;
  tierLabel?: string;
}

export interface EngineStatus {
  status: string;
  engine: string;
  runtime: string;
  pool: string;
  activeConnections: number;
  isolation: string;
}

export interface TransactionResponse {
  transactionId: string;
  status: TransactionOutcome;
  message: string;
  durationMs: number;
  newSourceBalance: number | null;
  newDestBalance: number | null;
}

export interface BenchmarkTierResult {
  threads: number;
  total: number;
  success: number;
  failed: number;
  rejected?: number;
  durationMs: number;
  tps: number;
  avgLatencyMs: number;
  p95LatencyMs: number;
  p99LatencyMs: number;
  invariantVerified: boolean;
}

export interface RaceTestResult {
  tx1Id: string;
  tx2Id: string;
  worker1Status: TransactionOutcome;
  worker2Status: TransactionOutcome;
  finalBalance: number;
}

export interface VolumeSummaryRow {
  type: string;
  status: string;
  count: number;
  amount: number;
}

export interface SqlOptimizationReport {
  unoptimizedOrMs: number;
  optimizedUnionAllMs: number;
  explainPlan: string[];
  volumeSummary: VolumeSummaryRow[];
}

export interface AuditRecord {
  transactionId: string;
  type: TransactionType;
  amount: number;
  thread: string;
  durationMs: number;
  sourceBalanceAfter: number | null;
  destinationBalanceAfter: number | null;
  timestamp?: string;
  localStatus?: TransactionOutcome;
}

export interface ThreadStat {
  thread: string;
  count: number;
  avgMs: number;
  maxMs: number;
}

export interface FailureStat {
  category: string;
  count: number;
}

export interface AuditFeedResponse {
  audits: AuditRecord[];
  threadStats: ThreadStat[];
  failures: FailureStat[];
}

export interface MdcLogEntry {
  id: string;
  timestamp: string;
  thread: string;
  level: 'INFO' | 'WARN' | 'ERROR' | 'SUCCESS';
  message: string;
  txId: string;
  account: string;
  op: string;
  result: string;
  durationMs: number;
  errorCategory: string;
}

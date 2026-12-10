import { Check, X } from 'lucide-react';
import type { PipelineVisualState } from '../hooks/useBankingEngine';

const STEPS = [
  { num: 1, title: 'Ingest', sub: 'Queue Intake' },
  { num: 2, title: 'Validate', sub: 'Early Gate' },
  { num: 3, title: 'Idempotency', sub: 'Unique TXN ID' },
  { num: 4, title: 'Row Lock', sub: 'min to max' },
  { num: 5, title: 'Balance', sub: 'Sufficiency' },
  { num: 6, title: '2PC Commit', sub: 'Atomic Write' },
  { num: 7, title: 'MDC Audit', sub: 'Trace Logged' },
];

export function LifecyclePipeline({ pipeline }: { pipeline: PipelineVisualState }) {
  return (
    <div className="surface-card p-5">
      <div className="flex flex-wrap items-center justify-between gap-2 mb-3.5">
        <div>
          <span className="text-[10px] font-mono uppercase tracking-[0.14em] text-[#5C6168] font-semibold">
            7-Step Transaction Lifecycle
          </span>
          <h3 className="text-sm font-bold text-[#141619]">Core Java Atomic Pipeline</h3>
        </div>
        <span
          className={`text-[11px] font-mono font-semibold px-2.5 py-0.5 rounded-full border ${
            pipeline.lastOutcome === 'SUCCESS'
              ? 'bg-[#EAF4EE] text-[#1E5E43] border-[#BBDCC7]'
              : pipeline.lastOutcome === 'FAILED' || pipeline.lastOutcome === 'REJECTED'
              ? 'bg-[#FCEEEE] text-[#A62626] border-[#F2C6C6]'
              : 'bg-[#F4F4F0] text-[#5C6168] border-[#E5E5E0]'
          }`}
        >
          {pipeline.lastOutcome ? `LAST RUN: ${pipeline.lastOutcome}` : 'PIPELINE READY'}
        </span>
      </div>

      <div className="grid grid-cols-2 sm:grid-cols-4 lg:grid-cols-7 gap-2">
        {STEPS.map((step) => {
          const isFailed = pipeline.failedAtStep === step.num;
          const isPassed =
            !isFailed &&
            pipeline.activeStep >= step.num &&
            (pipeline.failedAtStep === null || step.num < pipeline.failedAtStep);
          const isCurrent = pipeline.activeStep === step.num && pipeline.lastOutcome === null;

          let cardClass = 'bg-[#FAFAF8] border-[#E5E5E0] text-[#5C6168]';
          if (isFailed) {
            cardClass = 'bg-[#FCEEEE] border-[#E8AAAA] text-[#A62626] shadow-sm';
          } else if (isCurrent) {
            cardClass = 'bg-[#171A1E] border-[#0B0D0F] text-white shadow-sm';
          } else if (isPassed) {
            cardClass = 'bg-[#EAF4EE] border-[#BBDCC7] text-[#1E5E43]';
          }

          return (
            <div
              key={step.num}
              className={`rounded-lg border px-3 py-2.5 transition-all duration-150 ${cardClass}`}
            >
              <div className="flex items-center justify-between text-[10px] font-mono opacity-80">
                <span>0{step.num}</span>
                {isPassed && !isCurrent && <Check className="w-3 h-3" />}
                {isFailed && <X className="w-3 h-3" />}
              </div>
              <div className="text-xs font-bold mt-1 leading-tight">{step.title}</div>
              <div className="text-[10px] opacity-75 mt-0.5 truncate">{step.sub}</div>
            </div>
          );
        })}
      </div>
    </div>
  );
}

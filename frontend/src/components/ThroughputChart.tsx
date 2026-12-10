import { useState } from 'react';
import type { BenchmarkTierResult } from '../types/banking';

interface ThroughputChartProps {
  tiers: BenchmarkTierResult[];
}

export function ThroughputChart({ tiers }: ThroughputChartProps) {
  const [hoveredIdx, setHoveredIdx] = useState<number | null>(null);

  if (tiers.length === 0) return null;

  const maxTps = Math.max(...tiers.map((t) => t.tps), 1);
  const width = 640;
  const height = 220;
  const padLeft = 56;
  const padRight = 24;
  const padTop = 26;
  const padBottom = 38;
  const innerW = width - padLeft - padRight;
  const innerH = height - padTop - padBottom;
  const slotW = innerW / tiers.length;
  const barW = Math.min(68, slotW * 0.48);

  const gridTicks = [0, 0.25, 0.5, 0.75, 1];

  return (
    <div className="rounded-xl border border-[#E5E5E0] bg-[#FAFAF8] p-4">
      <div className="flex flex-wrap items-center justify-between gap-2 mb-3">
        <div>
          <div className="text-[11px] font-mono font-semibold uppercase tracking-wider text-[#5C6168]">
            Throughput Scaling Profile
          </div>
          <div className="text-xs text-[#5C6168]">
            Transactions per second (TPS) across 1, 5, 10, and 20 worker threads
          </div>
        </div>
        {hoveredIdx !== null && tiers[hoveredIdx] && (
          <div className="text-xs font-mono bg-white border border-[#D8D8D0] px-2.5 py-1 rounded-md shadow-sm tabular-nums">
            <span className="font-bold text-[#141619]">{tiers[hoveredIdx].threads}T:</span>{' '}
            <span className="text-[#1E5E43] font-semibold">
              {Math.round(tiers[hoveredIdx].tps).toLocaleString()} TPS
            </span>{' '}
            | P95 {tiers[hoveredIdx].p95LatencyMs.toFixed(2)}ms
          </div>
        )}
      </div>

      <svg
        viewBox={`0 0 ${width} ${height}`}
        className="w-full h-auto overflow-visible select-none"
        role="img"
        aria-label="Throughput scaling bar chart"
      >
        {/* Horizontal grid lines */}
        {gridTicks.map((ratio) => {
          const y = padTop + innerH * (1 - ratio);
          const tickVal = Math.round(maxTps * ratio);
          return (
            <g key={ratio}>
              <line
                x1={padLeft}
                y1={y}
                x2={width - padRight}
                y2={y}
                stroke="#E5E5E0"
                strokeDasharray={ratio === 0 ? undefined : '3 3'}
              />
              <text
                x={padLeft - 8}
                y={y + 3}
                textAnchor="end"
                fill="#8A8F96"
                fontSize="10"
                fontFamily="JetBrains Mono, monospace"
              >
                {tickVal >= 1000 ? `${(tickVal / 1000).toFixed(1)}k` : tickVal}
              </text>
            </g>
          );
        })}

        {/* Bars */}
        {tiers.map((tier, idx) => {
          const barH = Math.max(4, (tier.tps / maxTps) * innerH);
          const x = padLeft + slotW * idx + (slotW - barW) / 2;
          const y = padTop + innerH - barH;
          const isHovered = hoveredIdx === idx;
          const isPeak = tier.tps === maxTps;

          return (
            <g
              key={tier.threads}
              onMouseEnter={() => setHoveredIdx(idx)}
              onMouseLeave={() => setHoveredIdx(null)}
              className="cursor-pointer"
            >
              <rect
                x={x}
                y={y}
                width={barW}
                height={barH}
                rx={6}
                fill={isPeak ? '#1E5E43' : isHovered ? '#2E343D' : '#171A1E'}
                opacity={hoveredIdx !== null && !isHovered ? 0.72 : 1}
              />
              <text
                x={x + barW / 2}
                y={y - 7}
                textAnchor="middle"
                fill="#141619"
                fontSize="10.5"
                fontWeight="700"
                fontFamily="JetBrains Mono, monospace"
              >
                {Math.round(tier.tps).toLocaleString()}
              </text>
              <text
                x={x + barW / 2}
                y={padTop + innerH + 18}
                textAnchor="middle"
                fill="#5C6168"
                fontSize="11"
                fontWeight="600"
                fontFamily="JetBrains Mono, monospace"
              >
                {tier.threads} {tier.threads === 1 ? 'Thread' : 'Threads'}
              </text>
            </g>
          );
        })}
      </svg>
    </div>
  );
}

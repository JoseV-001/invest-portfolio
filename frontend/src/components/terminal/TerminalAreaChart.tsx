'use client';

import React, { useMemo, useState } from 'react';
import { AlertTriangle, XCircle } from 'lucide-react';
import { TerminalAssetRow, TerminalHistoryResponse, TerminalRange } from '../../types';

interface TerminalAreaChartProps {
  asset?: TerminalAssetRow | null;
  history?: TerminalHistoryResponse | null;
  range: TerminalRange;
  isLoading: boolean;
  onRangeChange: (r: TerminalRange) => void;
}

const RANGES: Array<{ value: TerminalRange; label: string; key: string }> = [
  { value: '1mo', label: '1M', key: '1' },
  { value: '3mo', label: '3M', key: '2' },
  { value: '6mo', label: '6M', key: '3' },
  { value: '1y', label: '1A', key: '4' }
];

function formatNum(val: number | null | undefined, isBenchmark: boolean): string {
  if (val === null || val === undefined || Number.isNaN(val)) return 'N/D';
  return val.toLocaleString('pt-BR', {
    minimumFractionDigits: isBenchmark ? 0 : 2,
    maximumFractionDigits: isBenchmark ? 0 : val < 1 ? 6 : 2
  });
}

function formatBrtDateTime(iso?: string | null): string {
  if (!iso) return 'N/D';
  try {
    return new Intl.DateTimeFormat('pt-BR', {
      timeZone: 'America/Sao_Paulo',
      day: '2-digit',
      month: '2-digit',
      hour: '2-digit',
      minute: '2-digit'
    }).format(new Date(iso));
  } catch {
    return 'N/D';
  }
}

export const TerminalAreaChart: React.FC<TerminalAreaChartProps> = ({
  asset,
  history,
  range,
  isLoading,
  onRangeChange
}) => {
  const [hoverIdx, setHoverIdx] = useState<number | null>(null);
  const points = useMemo(() => history?.points ?? [], [history?.points]);
  const isBenchmark = Boolean(asset?.benchmark);

  const width = 760;
  const height = 340;
  const padL = 16;
  const padR = 68;
  const padT = 20;
  const padB = 28;
  const plotW = width - padL - padR;
  const plotH = height - padT - padB;

  const chart = useMemo(() => {
    if (points.length === 0) return null;
    const closes = points.map((p) => Number(p.close));
    let minVal = Math.min(...closes);
    let maxVal = Math.max(...closes);
    if (asset?.averagePrice && asset.averagePrice > 0 && !isBenchmark) {
      minVal = Math.min(minVal, asset.averagePrice);
      maxVal = Math.max(maxVal, asset.averagePrice);
    }
    const span = maxVal - minVal || Math.max(maxVal * 0.02, 1);
    minVal -= span * 0.06;
    maxVal += span * 0.06;
    const totalSpan = maxVal - minVal || 1;

    const toX = (i: number) =>
      points.length === 1 ? padL + plotW / 2 : padL + (i / (points.length - 1)) * plotW;
    const toY = (v: number) => padT + (1 - (v - minVal) / totalSpan) * plotH;

    const linePath = points
      .map((p, i) => `${i === 0 ? 'M' : 'L'} ${toX(i).toFixed(1)} ${toY(Number(p.close)).toFixed(1)}`)
      .join(' ');
    const areaPath = `${linePath} L ${toX(points.length - 1).toFixed(1)} ${(padT + plotH).toFixed(1)} L ${toX(0).toFixed(1)} ${(padT + plotH).toFixed(1)} Z`;

    const avgY =
      asset?.averagePrice && asset.averagePrice > 0 && !isBenchmark
        ? toY(asset.averagePrice)
        : null;

    const gridLevels = [0, 0.25, 0.5, 0.75, 1].map((t) => ({
      y: padT + t * plotH,
      value: maxVal - t * totalSpan
    }));

    return { linePath, areaPath, toX, toY, avgY, gridLevels };
  }, [points, asset?.averagePrice, isBenchmark, plotW, plotH]);

  const hovered = hoverIdx !== null && points[hoverIdx] ? points[hoverIdx] : null;
  const pChg = history?.periodChangePercent;

  return (
    <section className="flex flex-col bg-black min-h-0 flex-1 overflow-hidden">
      {/* Header do gráfico */}
      <div className="px-4 py-2 border-b border-zinc-800 bg-zinc-950 flex flex-wrap items-center justify-between gap-2 shrink-0">
        <div>
          <div className="flex items-center gap-2">
            <span className="text-sm font-bold text-violet-400">{asset?.ticker || '—'}</span>
            <span className="text-xs text-zinc-400 truncate max-w-[260px]">{asset?.name || ''}</span>
            {history?.currency && (
              <span className="text-[10px] px-1.5 py-0.5 border border-zinc-800 text-zinc-400">
                {history.currency}
              </span>
            )}
          </div>
          <div className="flex items-center gap-3 text-[11px] tabular-nums mt-0.5">
            {hovered ? (
              <>
                <span className="text-zinc-400">{hovered.date}</span>
                <span className="text-violet-300 font-bold">Fech.: {formatNum(hovered.close, isBenchmark)}</span>
                <span className="text-zinc-400">
                  Máx/Mín: {formatNum(hovered.high, isBenchmark)} / {formatNum(hovered.low, isBenchmark)}
                </span>
                {hovered.volume !== null && (
                  <span className="text-zinc-500">Vol: {hovered.volume.toLocaleString('pt-BR')}</span>
                )}
              </>
            ) : (
              <>
                <span className="text-zinc-300 font-bold">
                  {asset?.price !== null && asset?.price !== undefined
                    ? formatNum(asset.price, isBenchmark)
                    : 'N/D'}
                </span>
                {pChg !== null && pChg !== undefined && (
                  <span className={pChg >= 0 ? 'text-emerald-400 font-semibold' : 'text-red-400 font-semibold'}>
                    {range.toUpperCase()}: {pChg > 0 ? '+' : ''}
                    {pChg.toFixed(2)}%
                  </span>
                )}
                {history?.updatedAt && (
                  <span className="text-zinc-500 text-[10px]">
                    Atualizado {formatBrtDateTime(history.updatedAt)} BRT
                  </span>
                )}
              </>
            )}
          </div>
        </div>

        <div className="flex items-center gap-1">
          {RANGES.map((r) => (
            <button
              key={r.value}
              type="button"
              onClick={() => onRangeChange(r.value)}
              className={`px-2.5 py-1 text-[11px] font-bold border transition ${
                range === r.value
                  ? 'border-violet-400 bg-violet-500/20 text-violet-200'
                  : 'border-zinc-800 bg-black text-zinc-400 hover:text-zinc-200 hover:border-zinc-700'
              }`}
              title={`Período ${r.label} (atalho: ${r.key})`}
            >
              [{r.key}] {r.label}
            </button>
          ))}
        </div>
      </div>

      {/* Avisos STALE / ERROR */}
      {history?.status === 'STALE' && (
        <div className="px-4 py-1.5 bg-amber-950/30 border-b border-amber-500/40 text-[11px] text-amber-300 flex items-center gap-2 shrink-0">
          <AlertTriangle className="w-3.5 h-3.5 shrink-0" />
          <span>
            Exibindo último histórico em cache ({formatBrtDateTime(history.updatedAt)} BRT) — {history.errorMessage}
          </span>
        </div>
      )}
      {history?.status === 'ERROR' && (
        <div className="px-4 py-1.5 bg-red-950/30 border-b border-red-500/40 text-[11px] text-red-300 flex items-center gap-2 shrink-0">
          <XCircle className="w-3.5 h-3.5 shrink-0" />
          <span>Histórico indisponível: {history.errorMessage || 'sem dados retornados pela fonte.'}</span>
        </div>
      )}

      {/* Área do gráfico SVG */}
      <div className="flex-1 flex items-center justify-center p-2 min-h-[260px] relative">
        {isLoading ? (
          <div className="text-xs text-violet-400 animate-pulse tracking-widest uppercase">
            Carregando série histórica...
          </div>
        ) : !chart || points.length === 0 ? (
          <div className="text-xs text-zinc-500 text-center px-6">
            {asset?.assetClass === 'CASH'
              ? 'Ativo de Caixa / Renda Fixa pós-fixada (sem cotação OHLCV de bolsa).'
              : 'Sem série histórica disponível para este ativo.'}
          </div>
        ) : (
          <svg
            viewBox={`0 0 ${width} ${height}`}
            className="w-full h-full max-h-full select-none"
            onMouseLeave={() => setHoverIdx(null)}
            onMouseMove={(e) => {
              const rect = e.currentTarget.getBoundingClientRect();
              const relX = ((e.clientX - rect.left) / rect.width) * width;
              const ratio = Math.max(0, Math.min(1, (relX - padL) / plotW));
              const idx = Math.round(ratio * (points.length - 1));
              setHoverIdx(idx);
            }}
          >
            <defs>
              <linearGradient id="amberAreaGrad" x1="0" y1="0" x2="0" y2="1">
                <stop offset="0%" stopColor="#a855f7" stopOpacity="0.38" />
                <stop offset="100%" stopColor="#8b5cf6" stopOpacity="0.02" />
              </linearGradient>
            </defs>

            {/* Grid horizontal */}
            {chart.gridLevels.map((g, i) => (
              <g key={i}>
                <line
                  x1={padL}
                  y1={g.y}
                  x2={padL + plotW}
                  y2={g.y}
                  stroke="#1f1f1f"
                  strokeWidth="1"
                />
                <text
                  x={padL + plotW + 6}
                  y={g.y + 3}
                  fill="#71717a"
                  fontSize="10"
                  fontFamily="monospace"
                >
                  {formatNum(g.value, isBenchmark)}
                </text>
              </g>
            ))}

            {/* Linha de preço médio da carteira */}
            {chart.avgY !== null && chart.avgY >= padT && chart.avgY <= padT + plotH && (
              <g>
                <line
                  x1={padL}
                  y1={chart.avgY}
                  x2={padL + plotW}
                  y2={chart.avgY}
                  stroke="#22c55e"
                  strokeWidth="1"
                  strokeDasharray="4 4"
                />
                <text
                  x={padL + 6}
                  y={chart.avgY - 4}
                  fill="#22c55e"
                  fontSize="9"
                  fontFamily="monospace"
                >
                  PM {formatNum(asset?.averagePrice, isBenchmark)}
                </text>
              </g>
            )}

            {/* Área e linha violeta */}
            <path d={chart.areaPath} fill="url(#amberAreaGrad)" />
            <path d={chart.linePath} fill="none" stroke="#a855f7" strokeWidth="2" />

            {/* Crosshair no hover */}
            {hoverIdx !== null && points[hoverIdx] && (
              <g>
                <line
                  x1={chart.toX(hoverIdx)}
                  y1={padT}
                  x2={chart.toX(hoverIdx)}
                  y2={padT + plotH}
                  stroke="#c084fc"
                  strokeWidth="1"
                  strokeDasharray="3 3"
                />
                <circle
                  cx={chart.toX(hoverIdx)}
                  cy={chart.toY(Number(points[hoverIdx].close))}
                  r="4"
                  fill="#c084fc"
                  stroke="#000000"
                  strokeWidth="1.5"
                />
              </g>
            )}

            {/* Eixo X inicial/final */}
            <text x={padL} y={height - 8} fill="#71717a" fontSize="10" fontFamily="monospace">
              {points[0].date}
            </text>
            <text
              x={padL + plotW}
              y={height - 8}
              fill="#71717a"
              fontSize="10"
              fontFamily="monospace"
              textAnchor="end"
            >
              {points[points.length - 1].date}
            </text>
          </svg>
        )}
      </div>
    </section>
  );
};

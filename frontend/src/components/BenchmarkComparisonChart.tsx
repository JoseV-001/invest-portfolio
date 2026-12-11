'use client';

import React, { useEffect, useState } from 'react';
import { Activity, RefreshCw } from 'lucide-react';
import { PortfolioBenchmarkResponse } from '../types';
import { fetchPortfolioBenchmark } from '../services/api';

interface BenchmarkComparisonChartProps {
  portfolioId?: number;
  refreshSignal?: number;
}

export const BenchmarkComparisonChart: React.FC<BenchmarkComparisonChartProps> = ({
  portfolioId = 1,
  refreshSignal = 0
}) => {
  const [months, setMonths] = useState<6 | 12>(12);
  const [data, setData] = useState<PortfolioBenchmarkResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = async (windowMonths: 6 | 12) => {
    setLoading(true);
    setError('');
    try {
      const res = await fetchPortfolioBenchmark(windowMonths, portfolioId);
      setData(res);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Erro ao carregar benchmark.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load(months);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [months, portfolioId, refreshSignal]);

  const series = data?.series || [];
  const allValues = series.flatMap((p) => [
    p.portfolioReturnPercent,
    p.cdiAccumulatedPercent,
    p.usdBrlChangePercent
  ]);
  const minVal = Math.min(0, ...allValues);
  const maxVal = Math.max(1, ...allValues);
  const span = Math.max(1, maxVal - minVal);

  const width = 720;
  const height = 180;
  const padX = 28;
  const padY = 18;

  const toX = (idx: number) =>
    series.length <= 1
      ? padX
      : padX + (idx / (series.length - 1)) * (width - padX * 2);
  const toY = (val: number) =>
    height - padY - ((val - minVal) / span) * (height - padY * 2);

  const buildPath = (getter: (p: (typeof series)[number]) => number) =>
    series.map((p, i) => `${i === 0 ? 'M' : 'L'} ${toX(i).toFixed(1)} ${toY(getter(p)).toFixed(1)}`).join(' ');

  return (
    <section className="rounded-2xl bg-slate-900/75 border border-slate-800/90 p-5 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2">
          <Activity className="w-4 h-4 text-emerald-400" />
          <h3 className="text-sm font-bold text-white">
            Rentabilidade Consolidada — Carteira vs. 100% CDI vs. USD/BRL
          </h3>
        </div>

        <div className="inline-flex bg-slate-950 border border-slate-800 rounded-xl p-0.5 text-xs font-semibold">
          {([6, 12] as const).map((m) => (
            <button
              key={m}
              type="button"
              onClick={() => setMonths(m)}
              className={`px-3 py-1 rounded-lg transition ${
                months === m ? 'bg-emerald-500/20 text-emerald-300' : 'text-slate-400 hover:text-white'
              }`}
            >
              {m}M
            </button>
          ))}
        </div>
      </div>

      {error ? (
        <div className="flex items-center justify-between gap-3 p-3 rounded-xl bg-rose-500/10 border border-rose-500/30 text-xs text-rose-200">
          <span>{error}</span>
          <button
            type="button"
            onClick={() => load(months)}
            className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-rose-500/20 font-semibold"
          >
            <RefreshCw className="w-3 h-3" /> Tentar novamente
          </button>
        </div>
      ) : loading && !data ? (
        <div className="h-44 rounded-xl bg-slate-950/60 animate-pulse" />
      ) : (
        data && (
          <>
            <div className="grid grid-cols-3 gap-3 text-xs">
              <div className="p-3 rounded-xl bg-slate-950/70 border border-slate-800">
                <span className="text-slate-400">Carteira ({months}M)</span>
                <div className="text-base font-extrabold text-emerald-300 tabular-nums mt-0.5">
                  {data.portfolioTotalReturnPercent >= 0 ? '+' : ''}
                  {Number(data.portfolioTotalReturnPercent).toFixed(2)}%
                </div>
              </div>
              <div className="p-3 rounded-xl bg-slate-950/70 border border-slate-800">
                <span className="text-slate-400">100% CDI ({months}M)</span>
                <div className="text-base font-extrabold text-sky-300 tabular-nums mt-0.5">
                  +{Number(data.cdiTotalReturnPercent).toFixed(2)}%
                </div>
              </div>
              <div className="p-3 rounded-xl bg-slate-950/70 border border-slate-800">
                <span className="text-slate-400">USD/BRL ({months}M)</span>
                <div className="text-base font-extrabold text-amber-300 tabular-nums mt-0.5">
                  {data.usdBrlTotalChangePercent >= 0 ? '+' : ''}
                  {Number(data.usdBrlTotalChangePercent).toFixed(2)}%
                </div>
              </div>
            </div>

            {series.length > 0 && (
              <div className="w-full overflow-x-auto">
                <svg
                  viewBox={`0 0 ${width} ${height}`}
                  className="w-full min-w-[480px] h-44"
                  role="img"
                  aria-label="Comparativo Carteira vs CDI vs Dólar"
                >
                  <line
                    x1={padX}
                    y1={toY(0)}
                    x2={width - padX}
                    y2={toY(0)}
                    stroke="#334155"
                    strokeDasharray="4 4"
                  />
                  <path
                    d={buildPath((p) => p.cdiAccumulatedPercent)}
                    fill="none"
                    stroke="#38bdf8"
                    strokeWidth="2.2"
                  />
                  <path
                    d={buildPath((p) => p.usdBrlChangePercent)}
                    fill="none"
                    stroke="#fbbf24"
                    strokeWidth="1.8"
                    strokeDasharray="4 3"
                  />
                  <path
                    d={buildPath((p) => p.portfolioReturnPercent)}
                    fill="none"
                    stroke="#34d399"
                    strokeWidth="2.8"
                  />
                </svg>
                <div className="flex justify-between px-6 text-[10px] font-mono text-slate-500">
                  {series.map((pt) => (
                    <span key={pt.competence}>{pt.label}</span>
                  ))}
                </div>
              </div>
            )}
          </>
        )
      )}
    </section>
  );
};

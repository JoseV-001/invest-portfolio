'use client';

import React from 'react';
import { BarChart3, TrendingDown, TrendingUp } from 'lucide-react';
import { CashFlowHistoryResponse } from '../types';
import { formatBrl } from '../utils/formatters';

interface CashFlowHistoryChartProps {
  history: CashFlowHistoryResponse | null;
  hideValues?: boolean;
}

const MASKED = 'R$ ••••••';

export const CashFlowHistoryChart: React.FC<CashFlowHistoryChartProps> = ({
  history,
  hideValues = false
}) => {
  if (!history || history.months.length === 0) {
    return null;
  }

  const maxValue = Math.max(
    1,
    ...history.months.flatMap((m) => [m.totalExpenses, m.totalInvested, m.totalIncome])
  );

  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-5">
      {/* Gráfico Gastos Totais vs Aportes */}
      <div className="lg:col-span-8 rounded-2xl bg-slate-900/75 border border-slate-800/90 p-5 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <BarChart3 className="w-4 h-4 text-emerald-400" />
            <h3 className="text-sm font-bold text-white">
              Histórico Mensal — Gastos Totais vs. Aportes
            </h3>
          </div>
          <div className="flex items-center gap-3 text-[11px]">
            <span className="inline-flex items-center gap-1.5 text-rose-300">
              <span className="w-2.5 h-2.5 rounded-sm bg-rose-500/80" /> Gastos
            </span>
            <span className="inline-flex items-center gap-1.5 text-emerald-300">
              <span className="w-2.5 h-2.5 rounded-sm bg-emerald-500/80" /> Aportes
            </span>
          </div>
        </div>

        <div className="flex flex-wrap gap-3 text-xs">
          <div className="px-3 py-1.5 rounded-xl bg-slate-950/70 border border-slate-800 inline-flex items-center gap-1.5">
            {history.expensesMoMChangePercent <= 0 ? (
              <TrendingDown className="w-3.5 h-3.5 text-emerald-400" />
            ) : (
              <TrendingUp className="w-3.5 h-3.5 text-rose-400" />
            )}
            <span className="text-slate-400">Gastos vs mês anterior:</span>
            <span
              className={`font-bold tabular-nums ${
                history.expensesMoMChangePercent <= 0 ? 'text-emerald-300' : 'text-rose-300'
              }`}
            >
              {history.expensesMoMChangePercent > 0 ? '+' : ''}
              {Number(history.expensesMoMChangePercent).toFixed(1)}%
            </span>
          </div>

          <div className="px-3 py-1.5 rounded-xl bg-slate-950/70 border border-slate-800 inline-flex items-center gap-1.5">
            <span className="text-slate-400">Aportes vs mês anterior:</span>
            <span
              className={`font-bold tabular-nums ${
                history.investedMoMChangePercent >= 0 ? 'text-emerald-300' : 'text-amber-300'
              }`}
            >
              {history.investedMoMChangePercent > 0 ? '+' : ''}
              {Number(history.investedMoMChangePercent).toFixed(1)}%
            </span>
          </div>
        </div>

        <div className="overflow-x-auto pt-2">
          <div className="min-w-[520px] grid grid-cols-12 gap-2 items-end h-44 px-1">
            {history.months.slice(-12).map((point) => {
              const expPct = Math.min(100, Math.round((point.totalExpenses / maxValue) * 100));
              const invPct = Math.min(100, Math.round((point.totalInvested / maxValue) * 100));
              return (
                <div key={point.competence} className="flex flex-col items-center gap-1.5 h-full justify-end">
                  <div className="w-full flex items-end justify-center gap-1 h-36">
                    <div
                      className="w-2.5 rounded-t bg-rose-500/80 transition-all"
                      style={{ height: `${Math.max(expPct, point.totalExpenses > 0 ? 4 : 0)}%` }}
                      title={`${point.label} • Gastos: ${hideValues ? MASKED : formatBrl(point.totalExpenses)}`}
                    />
                    <div
                      className="w-2.5 rounded-t bg-emerald-500/80 transition-all"
                      style={{ height: `${Math.max(invPct, point.totalInvested > 0 ? 4 : 0)}%` }}
                      title={`${point.label} • Aportes: ${hideValues ? MASKED : formatBrl(point.totalInvested)}`}
                    />
                  </div>
                  <span className="text-[10px] text-slate-400 font-mono">{point.label}</span>
                </div>
              );
            })}
          </div>
        </div>
      </div>

      {/* Distribuição por Categoria */}
      <div className="lg:col-span-4 rounded-2xl bg-slate-900/75 border border-slate-800/90 p-5 space-y-3">
        <h3 className="text-sm font-bold text-white">Gastos por Categoria</h3>
        {history.categoryDistribution.length === 0 ? (
          <p className="text-xs text-slate-500 py-8 text-center">
            Nenhum gasto registrado na competência selecionada.
          </p>
        ) : (
          <div className="space-y-3">
            {history.categoryDistribution.map((cat) => (
              <div key={cat.category} className="space-y-1">
                <div className="flex items-center justify-between text-xs">
                  <span className="text-slate-200 font-medium truncate">{cat.category}</span>
                  <span className="text-slate-400 tabular-nums">
                    {hideValues ? MASKED : formatBrl(cat.totalAmount)} ({Number(cat.sharePercent).toFixed(1)}%)
                  </span>
                </div>
                <div className="w-full h-1.5 rounded-full bg-slate-800 overflow-hidden">
                  <div
                    className="h-full rounded-full bg-gradient-to-r from-indigo-500 to-emerald-400"
                    style={{ width: `${Math.min(100, cat.sharePercent)}%` }}
                  />
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
};

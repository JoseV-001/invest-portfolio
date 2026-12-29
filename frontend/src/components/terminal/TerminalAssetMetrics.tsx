'use client';

import React from 'react';
import { Sparkles } from 'lucide-react';
import { TerminalAssetRow, TerminalHistoryResponse } from '../../types';

interface TerminalAssetMetricsProps {
  asset?: TerminalAssetRow | null;
  history?: TerminalHistoryResponse | null;
  onAnalyzeWithAi?: (ticker: string) => void;
}

function fmtCurrency(val: number | null | undefined, currency: string | null | undefined, isBenchmark: boolean): string {
  if (val === null || val === undefined || Number.isNaN(val)) return 'N/D';
  if (isBenchmark) return val.toLocaleString('pt-BR', { maximumFractionDigits: 0 });
  const prefix = currency === 'USD' ? '$ ' : 'R$ ';
  return (
    prefix +
    val.toLocaleString('pt-BR', {
      minimumFractionDigits: 2,
      maximumFractionDigits: val < 1 ? 6 : 2
    })
  );
}

const MetricRow: React.FC<{ label: string; value: string; valueClass?: string }> = ({
  label,
  value,
  valueClass = 'text-zinc-100'
}) => (
  <div className="flex items-center justify-between py-1.5 border-b border-zinc-900 text-[11px] tabular-nums">
    <span className="text-zinc-500">{label}</span>
    <span className={`font-semibold ${valueClass}`}>{value}</span>
  </div>
);

export const TerminalAssetMetrics: React.FC<TerminalAssetMetricsProps> = ({
  asset,
  history,
  onAnalyzeWithAi
}) => {
  if (!asset) {
    return (
      <aside className="lg:border-l border-t lg:border-t-0 border-zinc-800 bg-black p-4 text-xs text-zinc-500">
        Selecione um ativo para ver as métricas.
      </aside>
    );
  }

  const isBenchmark = asset.benchmark;
  const chg = asset.changePercent;
  const chgClass = chg === null || chg === undefined ? 'text-zinc-400' : chg >= 0 ? 'text-emerald-400' : 'text-red-400';
  const pl = asset.profitLossBrl;
  const plClass = pl === null || pl === undefined ? 'text-zinc-400' : pl >= 0 ? 'text-emerald-400' : 'text-red-400';

  return (
    <aside className="lg:border-l border-t lg:border-t-0 border-zinc-800 bg-black flex flex-col min-h-0 overflow-y-auto">
      <div className="px-3 py-1.5 border-b border-zinc-800 bg-zinc-950 text-[10px] tracking-widest text-zinc-400 uppercase shrink-0">
        Métricas de Mercado
      </div>
      <div className="px-3 py-2 space-y-0.5">
        <MetricRow label="Ticker" value={asset.ticker} valueClass="text-violet-400" />
        <MetricRow label="Status Fonte" value={asset.status} valueClass={asset.status === 'OK' ? 'text-emerald-400' : asset.status === 'STALE' ? 'text-amber-400' : 'text-red-400'} />
        <MetricRow label="Último Preço" value={fmtCurrency(asset.price, asset.currency, isBenchmark)} valueClass="text-violet-300" />
        <MetricRow label="Fech. Anterior" value={fmtCurrency(asset.previousClose, asset.currency, isBenchmark)} />
        <MetricRow
          label="Variação Dia"
          value={chg === null || chg === undefined ? 'N/D' : `${chg > 0 ? '+' : ''}${chg.toFixed(2)}%`}
          valueClass={chgClass}
        />
        <MetricRow label="Máxima Dia" value={fmtCurrency(asset.dayHigh, asset.currency, isBenchmark)} />
        <MetricRow label="Mínima Dia" value={fmtCurrency(asset.dayLow, asset.currency, isBenchmark)} />
        <MetricRow
          label="Volume"
          value={asset.volume !== null && asset.volume !== undefined ? asset.volume.toLocaleString('pt-BR') : 'N/D'}
        />
        <MetricRow label="Data Pregão" value={asset.quoteDate || 'N/D'} />
        <MetricRow label={`Máx. (${history?.range?.toUpperCase() || '—'})`} value={fmtCurrency(history?.periodHigh, history?.currency || asset.currency, isBenchmark)} />
        <MetricRow label={`Mín. (${history?.range?.toUpperCase() || '—'})`} value={fmtCurrency(history?.periodLow, history?.currency || asset.currency, isBenchmark)} />
      </div>

      {!isBenchmark && (
        <>
          <div className="px-3 py-1.5 border-y border-zinc-800 bg-zinc-950 text-[10px] tracking-widest text-violet-400 uppercase shrink-0 mt-2">
            Sua Posição
          </div>
          <div className="px-3 py-2 space-y-0.5">
            <MetricRow
              label="Quantidade"
              value={
                asset.quantity !== null && asset.quantity !== undefined
                  ? asset.quantity.toLocaleString('pt-BR', { maximumFractionDigits: 8 })
                  : 'N/D'
              }
            />
            <MetricRow label="Preço Médio" value={fmtCurrency(asset.averagePrice, asset.currency, false)} />
            <MetricRow
              label="Valor Atual (BRL)"
              value={
                asset.totalValueBrl !== null && asset.totalValueBrl !== undefined
                  ? 'R$ ' + asset.totalValueBrl.toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
                  : 'N/D'
              }
            />
            <MetricRow
              label="Resultado (BRL)"
              value={
                pl !== null && pl !== undefined
                  ? `${pl > 0 ? '+' : ''}R$ ${pl.toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
                  : 'N/D'
              }
              valueClass={plClass}
            />
            <MetricRow
              label="Rentabilidade"
              value={
                asset.profitLossPercent !== null && asset.profitLossPercent !== undefined
                  ? `${asset.profitLossPercent > 0 ? '+' : ''}${asset.profitLossPercent.toFixed(2)}%`
                  : 'N/D'
              }
              valueClass={plClass}
            />
          </div>
        </>
      )}

      {asset.errorMessage && (
        <div className="m-3 p-2 border border-red-500/40 bg-red-950/20 text-[10px] text-red-300 break-words">
          {asset.errorMessage}
        </div>
      )}

      {onAnalyzeWithAi && !isBenchmark && asset.assetClass !== 'CASH' && (
        <div className="p-3 mt-auto border-t border-zinc-900">
          <button
            type="button"
            onClick={() => onAnalyzeWithAi(asset.ticker)}
            className="w-full inline-flex items-center justify-center gap-1.5 px-3 py-2 border border-violet-500/50 bg-gradient-to-r from-violet-600/25 to-purple-600/25 hover:from-violet-600/35 hover:to-purple-600/35 text-violet-200 text-[11px] font-bold transition"
          >
            <Sparkles className="w-3.5 h-3.5 text-violet-300" />
            <span>Analisar {asset.ticker} com IA</span>
          </button>
        </div>
      )}
    </aside>
  );
};

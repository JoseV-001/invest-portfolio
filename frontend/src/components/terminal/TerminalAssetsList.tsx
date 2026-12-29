'use client';

import React from 'react';
import { AlertTriangle, XCircle } from 'lucide-react';
import { TerminalAssetRow } from '../../types';

interface TerminalAssetsListProps {
  assets: TerminalAssetRow[];
  selectedTicker: string | null;
  onSelect: (ticker: string) => void;
}

function formatPrice(val: number | null, currency: string | null, isBenchmark: boolean): string {
  if (val === null || val === undefined || Number.isNaN(val)) return 'N/D';
  if (isBenchmark) {
    return val.toLocaleString('pt-BR', { maximumFractionDigits: 0 });
  }
  const prefix = currency === 'USD' ? '$ ' : 'R$ ';
  return (
    prefix +
    val.toLocaleString('pt-BR', {
      minimumFractionDigits: 2,
      maximumFractionDigits: val < 1 ? 6 : 2
    })
  );
}

export const TerminalAssetsList: React.FC<TerminalAssetsListProps> = ({
  assets,
  selectedTicker,
  onSelect
}) => {
  return (
    <aside className="flex flex-col border-b lg:border-b-0 lg:border-r border-zinc-800 bg-black min-h-0">
      <div className="px-3 py-1.5 border-b border-zinc-800 bg-zinc-950 flex items-center justify-between text-[10px] tracking-widest text-zinc-400 uppercase shrink-0">
        <span>Ativos ({assets.length})</span>
        <span className="text-zinc-600">↑ / ↓</span>
      </div>

      <div className="overflow-y-auto flex-1 max-h-64 lg:max-h-none">
        {assets.length === 0 ? (
          <div className="p-4 text-xs text-zinc-500">Nenhum ativo encontrado.</div>
        ) : (
          <table className="w-full text-left border-collapse text-[11px] tabular-nums">
            <thead className="sticky top-0 bg-zinc-950 text-[9px] text-zinc-500 uppercase border-b border-zinc-800">
              <tr>
                <th className="py-1.5 px-2.5 font-normal">Ticker</th>
                <th className="py-1.5 px-2 font-normal text-right">Preço</th>
                <th className="py-1.5 px-2.5 font-normal text-right">Var %</th>
              </tr>
            </thead>
            <tbody>
              {assets.map((asset) => {
                const active = asset.ticker === selectedTicker;
                const isErr = asset.status === 'ERROR';
                const isStale = asset.stale || asset.status === 'STALE';
                const chg = asset.changePercent;
                const chgColor =
                  chg === null || chg === undefined
                    ? 'text-zinc-500'
                    : chg > 0
                      ? 'text-emerald-400'
                      : chg < 0
                        ? 'text-red-400'
                        : 'text-zinc-400';

                return (
                  <tr
                    key={asset.ticker}
                    onClick={() => onSelect(asset.ticker)}
                    title={
                      isErr
                        ? asset.errorMessage || 'Erro ao obter cotação'
                        : isStale
                          ? `Cache desatualizado: ${asset.errorMessage || ''}`
                          : `${asset.name}${asset.quoteDate ? ` · Pregão ${asset.quoteDate}` : ''}`
                    }
                    className={`cursor-pointer border-b border-zinc-900 transition ${
                      active
                        ? 'bg-violet-500/15 border-l-2 border-l-violet-400'
                        : 'hover:bg-zinc-900/70'
                    }`}
                  >
                    <td className="py-1.5 px-2.5">
                      <div className="flex items-center gap-1.5">
                        <span className={`font-bold ${active ? 'text-violet-300' : asset.benchmark ? 'text-purple-400' : 'text-zinc-100'}`}>
                          {asset.ticker}
                        </span>
                        {isErr && <XCircle className="w-3 h-3 text-red-400 shrink-0" />}
                        {!isErr && isStale && <AlertTriangle className="w-3 h-3 text-amber-400 shrink-0" />}
                      </div>
                      <div className="text-[9px] text-zinc-500 truncate max-w-[115px]">
                        {isErr ? 'ERRO COT.' : asset.quoteDate || asset.assetClass || '—'}
                      </div>
                    </td>
                    <td className={`py-1.5 px-2 text-right font-medium ${isErr ? 'text-red-400' : 'text-zinc-200'}`}>
                      {isErr ? 'N/D' : formatPrice(asset.price, asset.currency, asset.benchmark)}
                    </td>
                    <td className={`py-1.5 px-2.5 text-right font-semibold ${isErr ? 'text-red-400' : chgColor}`}>
                      {isErr || chg === null || chg === undefined
                        ? '—'
                        : `${chg > 0 ? '+' : ''}${chg.toFixed(2)}%`}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        )}
      </div>
    </aside>
  );
};

'use client';

import React, { useEffect, useState } from 'react';
import Link from 'next/link';
import { AlertTriangle, ArrowLeft, RefreshCw, Sparkles, Terminal as TerminalIcon } from 'lucide-react';
import { TerminalMacro, TerminalMacroIndicator } from '../../types';

interface TerminalMacroBarProps {
  macro?: TerminalMacro | null;
  lastGeneratedAt?: string | null;
  isLoading: boolean;
  onRefresh: () => void;
  onOpenAi: () => void;
}

function formatBrtTime(iso?: string | null): string {
  if (!iso) return '--:--:--';
  try {
    return new Intl.DateTimeFormat('pt-BR', {
      timeZone: 'America/Sao_Paulo',
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit'
    }).format(new Date(iso));
  } catch {
    return '--:--:--';
  }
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

const MacroChip: React.FC<{ indicator?: TerminalMacroIndicator | null; fallbackLabel: string; decimals?: number }> = ({
  indicator,
  fallbackLabel,
  decimals = 2
}) => {
  const isError = !indicator || indicator.status === 'ERROR' || indicator.value === null;
  const isStale = Boolean(indicator?.stale);

  return (
    <div
      className={`flex items-center gap-2 px-3 py-1.5 border ${
        isError
          ? 'border-red-500/50 bg-red-950/20'
          : isStale
            ? 'border-amber-500/60 bg-amber-950/20'
            : 'border-zinc-800 bg-zinc-950'
      }`}
      title={
        isError
          ? indicator?.errorMessage || 'Indisponível'
          : isStale
            ? `Dado desatualizado (cache ${formatBrtDateTime(indicator?.updatedAt)}): ${indicator?.errorMessage || ''}`
            : `Ref.: ${indicator?.referenceDate || '—'} · Atualizado ${formatBrtDateTime(indicator?.updatedAt)}`
      }
    >
      <span className="text-[10px] tracking-widest text-zinc-400 uppercase">{indicator?.label || fallbackLabel}</span>
      {isError ? (
        <span className="text-xs font-bold text-red-400">N/D</span>
      ) : (
        <span className="text-xs font-bold text-violet-400 tabular-nums">
          {indicator?.unit === 'BRL' ? 'R$ ' : ''}
          {Number(indicator?.value).toLocaleString('pt-BR', {
            minimumFractionDigits: decimals,
            maximumFractionDigits: decimals
          })}
          {indicator?.unit === '% a.a.' ? '%' : ''}
        </span>
      )}
      {isStale && <AlertTriangle className="w-3 h-3 text-amber-400 shrink-0" />}
    </div>
  );
};

export const TerminalMacroBar: React.FC<TerminalMacroBarProps> = ({
  macro,
  lastGeneratedAt,
  isLoading,
  onRefresh,
  onOpenAi
}) => {
  const [nowClock, setNowClock] = useState<string>('');

  useEffect(() => {
    const update = () => {
      setNowClock(
        new Intl.DateTimeFormat('pt-BR', {
          timeZone: 'America/Sao_Paulo',
          hour: '2-digit',
          minute: '2-digit',
          second: '2-digit'
        }).format(new Date())
      );
    };
    update();
    const id = window.setInterval(update, 1000);
    return () => window.clearInterval(id);
  }, []);

  return (
    <header className="border-b border-zinc-800 bg-black px-3 py-2 flex flex-wrap items-center justify-between gap-2 shrink-0">
      <div className="flex items-center gap-3">
        <Link
          href="/"
          className="inline-flex items-center gap-1.5 px-2.5 py-1 border border-zinc-800 hover:border-violet-500/60 bg-zinc-950 text-[11px] text-zinc-300 hover:text-violet-300 transition"
        >
          <ArrowLeft className="w-3.5 h-3.5" />
          <span>Dashboard</span>
        </Link>
        <div className="flex items-center gap-1.5 text-violet-400 font-bold text-xs tracking-wider">
          <TerminalIcon className="w-4 h-4" />
          <span>INVEST TERMINAL</span>
          <span className="text-[10px] text-zinc-500 font-normal hidden sm:inline">BR</span>
        </div>
      </div>

      <div className="flex flex-wrap items-center gap-1.5">
        <MacroChip indicator={macro?.selicMeta} fallbackLabel="SELIC META" decimals={2} />
        <MacroChip indicator={macro?.ipca12m} fallbackLabel="IPCA 12M" decimals={2} />
        <MacroChip indicator={macro?.ptaxVenda} fallbackLabel="PTAX VENDA" decimals={4} />
      </div>

      <div className="flex items-center gap-2 text-[11px] text-zinc-400">
        <span className="hidden md:inline tabular-nums">
          BRT <span className="text-zinc-200">{nowClock || '--:--:--'}</span>
        </span>
        {lastGeneratedAt && (
          <span className="hidden xl:inline text-zinc-500 tabular-nums">
            SYNC {formatBrtTime(lastGeneratedAt)}
          </span>
        )}
        <button
          type="button"
          onClick={onOpenAi}
          className="inline-flex items-center gap-1.5 px-2.5 py-1 border border-purple-500/60 bg-purple-600/20 hover:bg-purple-600/30 text-purple-200 text-[11px] font-bold transition"
          title="Abrir Copiloto IA (atalho: A)"
        >
          <Sparkles className="w-3 h-3 text-purple-300" />
          <span>[A] COPILOTO IA</span>
        </button>
        <button
          type="button"
          onClick={onRefresh}
          disabled={isLoading}
          className="inline-flex items-center gap-1.5 px-2.5 py-1 border border-violet-500/50 bg-violet-500/10 hover:bg-violet-500/20 text-violet-300 text-[11px] font-bold transition disabled:opacity-50"
          title="Atualizar dados (atalho: R — cooldown 25s)"
        >
          <RefreshCw className={`w-3 h-3 ${isLoading ? 'animate-spin' : ''}`} />
          <span>[R] SYNC</span>
        </button>
      </div>
    </header>
  );
};

'use client';

import React from 'react';
import { TerminalSourceStatus } from '../../types';

interface TerminalStatusFooterProps {
  sources: TerminalSourceStatus[];
}

function formatBrtShort(iso?: string | null): string {
  if (!iso) return '—';
  try {
    return new Intl.DateTimeFormat('pt-BR', {
      timeZone: 'America/Sao_Paulo',
      day: '2-digit',
      month: '2-digit',
      hour: '2-digit',
      minute: '2-digit'
    }).format(new Date(iso));
  } catch {
    return '—';
  }
}

const SOURCE_LABELS: Record<string, string> = {
  BCB_SGS_SELIC: 'BCB SGS (Selic)',
  BCB_SGS_IPCA: 'BCB SGS (IPCA)',
  BCB_PTAX: 'BCB PTAX',
  YAHOO_FINANCE: 'Yahoo Finance'
};

export const TerminalStatusFooter: React.FC<TerminalStatusFooterProps> = ({ sources }) => {
  return (
    <footer className="border-t border-zinc-800 bg-zinc-950 px-3 py-1.5 flex flex-wrap items-center justify-between gap-2 text-[10px] shrink-0">
      <div className="flex flex-wrap items-center gap-2">
        <span className="text-zinc-500 tracking-widest uppercase">Fontes:</span>
        {sources.map((src) => {
          const isOk = src.status === 'OK';
          const isStale = src.status === 'STALE' || src.stale;
          const dotColor = isOk ? 'bg-emerald-400' : isStale ? 'bg-amber-400' : 'bg-red-400';
          const textColor = isOk ? 'text-emerald-400' : isStale ? 'text-amber-400' : 'text-red-400';
          const statusLabel = isOk ? 'ONLINE' : isStale ? 'DESATUALIZADO (CACHE)' : 'ERRO';

          return (
            <div
              key={src.source}
              className="inline-flex items-center gap-1.5 px-2 py-0.5 border border-zinc-800 bg-black"
              title={src.message || statusLabel}
            >
              <span className={`w-1.5 h-1.5 rounded-full ${dotColor}`} />
              <span className="text-zinc-300">{SOURCE_LABELS[src.source] || src.source}:</span>
              <span className={`font-bold ${textColor}`}>{statusLabel}</span>
              {src.updatedAt && (
                <span className="text-zinc-500 tabular-nums">({formatBrtShort(src.updatedAt)})</span>
              )}
            </div>
          );
        })}
      </div>

      <div className="text-zinc-500 hidden lg:block">
        Atalhos: <span className="text-zinc-300">↑/↓</span> ativo ·{' '}
        <span className="text-zinc-300">1–4</span> período ·{' '}
        <span className="text-zinc-300">A</span> IA ·{' '}
        <span className="text-zinc-300">R</span> atualizar
      </div>
    </footer>
  );
};

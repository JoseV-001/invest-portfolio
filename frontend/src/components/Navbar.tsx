'use client';

import React from 'react';
import Link from 'next/link';
import {
  Clock,
  DollarSign,
  Eye,
  EyeOff,
  KeyRound,
  LogOut,
  PieChart,
  Plus,
  RefreshCw,
  ShieldCheck,
  Sparkles,
  Terminal,
  User as UserIcon,
  WifiOff
} from 'lucide-react';
import { formatTimestampPtBr } from '../utils/formatters';

interface NavbarProps {
  usdRate?: number;
  lastUpdatedAt?: string;
  isOfflineDemo?: boolean;
  hideValues?: boolean;
  onToggleHideValues: () => void;
  onOpenAiCopilot: () => void;
  onNewTransaction: () => void;
  onRefresh: () => void;
  isLoading?: boolean;
  userName?: string;
  userRole?: string;
  onOpenChangePassword?: () => void;
  onLogout?: () => void;
}

export const Navbar: React.FC<NavbarProps> = ({
  usdRate,
  lastUpdatedAt,
  isOfflineDemo = false,
  hideValues = false,
  onToggleHideValues,
  onOpenAiCopilot,
  onNewTransaction,
  onRefresh,
  isLoading = false,
  userName,
  userRole,
  onOpenChangePassword,
  onLogout
}) => {
  return (
    <header className="sticky top-0 z-40 border-b border-zinc-800/90 bg-black/90 backdrop-blur-xl supports-[backdrop-filter]:bg-black/80 shadow-lg shadow-black/50">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-3 flex items-center justify-between gap-3">
        {/* Brand & Status */}
        <div className="flex items-center gap-3 min-w-0 shrink-0">
          <div className="relative p-2 rounded-xl bg-gradient-to-br from-violet-500/25 via-purple-600/15 to-black border border-violet-500/40 text-violet-400 shadow-inner shrink-0">
            <PieChart className="w-5 h-5" />
          </div>
          <div className="min-w-0">
            <div className="flex items-center gap-2">
              <h1 className="font-bold text-base sm:text-lg tracking-tight text-white whitespace-nowrap">
                Invest<span className="text-violet-400">Portfolio</span>
              </h1>
              {isOfflineDemo ? (
                <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[10px] font-semibold uppercase tracking-wider bg-amber-500/15 text-amber-300 border border-amber-500/30 whitespace-nowrap">
                  <WifiOff className="w-3 h-3" />
                  Demo
                </span>
              ) : (
                <span className="hidden sm:inline-flex items-center gap-1.5 px-2 py-0.5 rounded-full text-[10px] font-semibold uppercase tracking-wider bg-violet-500/15 text-violet-300 border border-violet-500/30 whitespace-nowrap">
                  <span className="w-1.5 h-1.5 rounded-full bg-violet-400 animate-pulse" />
                  Live
                </span>
              )}
            </div>
            <p className="text-[11px] text-zinc-400 hidden xl:block whitespace-nowrap">
              B3, Exterior (USD), FIIs, ETFs, Cripto &amp; Caixa
            </p>
          </div>
        </div>

        {/* Telemetry & Actions (single clean row, zero wrapping/squishing) */}
        <div className="flex items-center gap-1.5 sm:gap-2 overflow-x-auto no-scrollbar py-0.5">
          {/* Timestamp */}
          <div
            className="hidden 2xl:inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg bg-zinc-950 border border-zinc-800 text-[11px] text-zinc-400 whitespace-nowrap shrink-0"
            title="Horário da última sincronização de cotações"
          >
            <Clock className="w-3.5 h-3.5 text-zinc-500 shrink-0" />
            <span className="text-zinc-200 font-medium tabular-nums">
              {formatTimestampPtBr(lastUpdatedAt)}
            </span>
          </div>

          {/* Badge Câmbio USD/BRL */}
          {typeof usdRate === 'number' && usdRate > 0 && (
            <div
              className="hidden md:inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg bg-zinc-950 border border-violet-500/30 text-xs whitespace-nowrap shrink-0"
              title="Taxa de câmbio comercial USD/BRL aplicada na consolidação"
            >
              <DollarSign className="w-3.5 h-3.5 text-violet-400 shrink-0" />
              <span className="text-zinc-400 hidden xl:inline">USD</span>
              <span className="font-bold text-violet-300 tabular-nums">
                R$ {usdRate.toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 4 })}
              </span>
            </div>
          )}

          {/* Modo Terminal */}
          <Link
            href="/terminal"
            className="inline-flex items-center gap-1.5 px-2.5 py-2 rounded-lg bg-black hover:bg-zinc-900 border border-violet-500/45 text-xs font-mono font-semibold text-violet-300 transition-all whitespace-nowrap shrink-0"
            title="Abrir Modo Terminal"
          >
            <Terminal className="w-3.5 h-3.5 text-violet-400 shrink-0" />
            <span className="hidden lg:inline">Terminal</span>
          </Link>

          {/* Ocultar/Mostrar Valores */}
          <button
            type="button"
            onClick={onToggleHideValues}
            aria-pressed={hideValues}
            className={`inline-flex items-center gap-1.5 px-2.5 py-2 rounded-lg border text-xs font-medium transition-all whitespace-nowrap shrink-0 ${
              hideValues
                ? 'bg-amber-500/15 hover:bg-amber-500/25 border-amber-500/35 text-amber-200'
                : 'bg-zinc-950 hover:bg-zinc-900 border-zinc-800 hover:border-zinc-700 text-zinc-300'
            }`}
            title={hideValues ? 'Mostrar valores' : 'Ocultar valores'}
          >
            {hideValues ? (
              <Eye className="w-3.5 h-3.5 text-amber-300 shrink-0" />
            ) : (
              <EyeOff className="w-3.5 h-3.5 text-zinc-400 shrink-0" />
            )}
          </button>

          {/* Atualizar Cotações */}
          <button
            type="button"
            onClick={onRefresh}
            disabled={isLoading}
            className="inline-flex items-center gap-1.5 px-2.5 py-2 rounded-lg bg-zinc-950 hover:bg-zinc-900 border border-zinc-800 hover:border-zinc-700 text-xs font-medium text-zinc-300 transition-all disabled:opacity-60 disabled:cursor-not-allowed whitespace-nowrap shrink-0"
            title="Atualizar cotações e câmbio"
          >
            <RefreshCw className={`w-3.5 h-3.5 shrink-0 ${isLoading ? 'animate-spin text-violet-400' : 'text-zinc-400'}`} />
          </button>

          {/* CTA Copiloto IA */}
          <button
            type="button"
            onClick={onOpenAiCopilot}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg bg-violet-600/15 hover:bg-violet-600/25 border border-violet-500/45 hover:border-violet-400/70 text-xs font-semibold text-violet-200 transition-all whitespace-nowrap shrink-0"
            title="Abrir Copiloto Financeiro IA"
          >
            <Sparkles className="w-3.5 h-3.5 text-violet-400 shrink-0" />
            <span className="hidden sm:inline">Copiloto IA</span>
          </button>

          {/* CTA Novo Lançamento */}
          <button
            type="button"
            onClick={onNewTransaction}
            className="inline-flex items-center gap-1.5 bg-gradient-to-r from-violet-600 to-purple-600 hover:from-violet-500 hover:to-purple-500 text-white font-semibold text-xs px-3 py-2 rounded-lg transition-all shadow-md shadow-violet-950/60 active:scale-[0.98] whitespace-nowrap shrink-0"
          >
            <Plus className="w-4 h-4 stroke-[2.5] shrink-0" />
            <span className="hidden sm:inline">Novo Lançamento</span>
          </button>

          {userName && (
            <div className="flex items-center gap-1.5 pl-2 border-l border-zinc-800 shrink-0">
              {userRole === 'ADMIN' && (
                <Link
                  href="/admin"
                  className="inline-flex items-center gap-1 px-2.5 py-2 rounded-lg bg-violet-500/15 hover:bg-violet-500/25 border border-violet-500/35 text-xs font-semibold text-violet-200 transition whitespace-nowrap shrink-0"
                  title="Painel Administrativo"
                >
                  <ShieldCheck className="w-3.5 h-3.5 text-violet-300 shrink-0" />
                  <span className="hidden xl:inline">Admin</span>
                </Link>
              )}
              <span
                className="hidden xl:inline-flex items-center gap-1.5 px-2 py-1.5 text-xs text-zinc-300 font-medium whitespace-nowrap"
                title={userName}
              >
                <UserIcon className="w-3.5 h-3.5 text-violet-400 shrink-0" />
                <span className="max-w-[110px] truncate">{userName}</span>
              </span>
              {onOpenChangePassword && (
                <button
                  type="button"
                  onClick={onOpenChangePassword}
                  className="inline-flex items-center justify-center p-2 rounded-lg bg-zinc-950 hover:bg-zinc-900 border border-zinc-800 text-zinc-300 hover:text-violet-300 transition shrink-0"
                  title="Alterar Senha"
                >
                  <KeyRound className="w-3.5 h-3.5 text-violet-400" />
                </button>
              )}
              {onLogout && (
                <button
                  type="button"
                  onClick={onLogout}
                  className="inline-flex items-center justify-center p-2 rounded-lg bg-zinc-950 hover:bg-rose-500/15 border border-zinc-800 hover:border-rose-500/35 text-zinc-300 hover:text-rose-300 transition shrink-0"
                  title="Sair"
                >
                  <LogOut className="w-3.5 h-3.5" />
                </button>
              )}
            </div>
          )}
        </div>
      </div>
    </header>
  );
};

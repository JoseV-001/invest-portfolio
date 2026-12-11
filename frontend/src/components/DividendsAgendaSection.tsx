'use client';

import React, { useCallback, useEffect, useState } from 'react';
import { CalendarCheck, Plus, ShieldCheck, Trash2 } from 'lucide-react';
import {
  AssetClass,
  CurrencyType,
  DividendStatus,
  DividendsOverview,
  DividendType
} from '../types';
import {
  createDividendEntry,
  deleteDividendEntry,
  fetchDividendsOverview
} from '../services/api';
import { formatBrl } from '../utils/formatters';

interface DividendsAgendaSectionProps {
  hideValues?: boolean;
  refreshSignal?: number;
  onNotify: (type: 'success' | 'error', text: string) => void;
}

const MASKED = 'R$ ••••••';

function currentCompetence(): string {
  const now = new Date();
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;
}

export const DividendsAgendaSection: React.FC<DividendsAgendaSectionProps> = ({
  hideValues = false,
  refreshSignal = 0,
  onNotify
}) => {
  const [competence, setCompetence] = useState(currentCompetence);
  const [overview, setOverview] = useState<DividendsOverview | null>(null);
  const [loading, setLoading] = useState(true);
  const [showForm, setShowForm] = useState(false);

  const [ticker, setTicker] = useState('');
  const [assetClass, setAssetClass] = useState<AssetClass>('FIIS');
  const [dividendType, setDividendType] = useState<DividendType>('RENDIMENTO');
  const [originalAmount, setOriginalAmount] = useState('');
  const [currency, setCurrency] = useState<CurrencyType>('BRL');
  const [paymentDate, setPaymentDate] = useState(`${currentCompetence()}-15`);
  const [status, setStatus] = useState<DividendStatus>('RECEIVED');
  const [saving, setSaving] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const res = await fetchDividendsOverview(competence);
      setOverview(res);
    } catch (err: unknown) {
      onNotify('error', err instanceof Error ? err.message : 'Erro ao carregar agenda de proventos.');
    } finally {
      setLoading(false);
    }
  }, [competence, onNotify]);

  useEffect(() => {
    load();
  }, [load, refreshSignal]);

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    const amt = parseFloat(originalAmount.replace(',', '.'));
    if (!ticker.trim() || isNaN(amt) || amt <= 0) {
      onNotify('error', 'Informe ticker e valor válido maior que zero.');
      return;
    }
    try {
      setSaving(true);
      await createDividendEntry({
        ticker: ticker.trim().toUpperCase(),
        assetClass,
        dividendType,
        originalAmount: Number(amt.toFixed(4)),
        currency,
        paymentDate,
        status
      });
      setTicker('');
      setOriginalAmount('');
      setShowForm(false);
      onNotify('success', 'Provento registrado na agenda com sucesso.');
      await load();
    } catch (err: unknown) {
      onNotify('error', err instanceof Error ? err.message : 'Erro ao registrar provento.');
    } finally {
      setSaving(false);
    }
  };

  const handleDelete = async (id: number) => {
    try {
      await deleteDividendEntry(id);
      onNotify('success', 'Provento removido da agenda.');
      await load();
    } catch (err: unknown) {
      onNotify('error', err instanceof Error ? err.message : 'Erro ao remover provento.');
    }
  };

  const cov = overview?.subscriptionCoverage;
  const covPct = cov ? Math.min(100, Number(cov.coveragePercent)) : 0;

  return (
    <div className="space-y-5">
      {/* Barra de Cobertura de Assinaturas pela Renda Passiva */}
      <div className="rounded-2xl bg-slate-900/75 border border-slate-800/90 p-5 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <div className="p-2 rounded-xl bg-emerald-500/15 text-emerald-400">
              <ShieldCheck className="w-4 h-4" />
            </div>
            <div>
              <h3 className="text-sm font-bold text-white">
                Agenda de Proventos &amp; Cobertura de Assinaturas
              </h3>
              <p className="text-xs text-slate-400">
                Cruzamento automático entre renda passiva e assinaturas do Fluxo Mensal
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <input
              type="month"
              value={competence}
              onChange={(e) => setCompetence(e.target.value)}
              className="px-3 py-1.5 rounded-xl bg-slate-950 border border-slate-700 text-xs text-white font-semibold"
            />
            <button
              type="button"
              onClick={() => setShowForm((prev) => !prev)}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-emerald-500 hover:bg-emerald-400 text-slate-950 text-xs font-bold"
            >
              <Plus className="w-3.5 h-3.5 stroke-[2.5]" />
              <span>Agendar / Registrar</span>
            </button>
          </div>
        </div>

        {loading && !overview ? (
          <div className="h-24 rounded-xl bg-slate-950/60 animate-pulse" />
        ) : (
          overview && cov && (
            <>
              <div className="grid grid-cols-2 lg:grid-cols-4 gap-3 text-xs">
                <div className="p-3 rounded-xl bg-slate-950/70 border border-slate-800">
                  <div className="text-slate-400">Recebido ({overview.competence})</div>
                  <div className="text-base font-extrabold text-emerald-300 mt-0.5 tabular-nums">
                    {hideValues ? MASKED : formatBrl(overview.receivedMonthBrl)}
                  </div>
                </div>
                <div className="p-3 rounded-xl bg-slate-950/70 border border-slate-800">
                  <div className="text-slate-400">Provisionado (Futuro)</div>
                  <div className="text-base font-extrabold text-amber-300 mt-0.5 tabular-nums">
                    {hideValues ? MASKED : formatBrl(overview.provisionedMonthBrl)}
                  </div>
                </div>
                <div className="p-3 rounded-xl bg-slate-950/70 border border-slate-800">
                  <div className="text-slate-400">Média Mensal (12M)</div>
                  <div className="text-base font-extrabold text-sky-300 mt-0.5 tabular-nums">
                    {hideValues ? MASKED : formatBrl(overview.monthlyAverageBrl)}
                  </div>
                </div>
                <div className="p-3 rounded-xl bg-slate-950/70 border border-slate-800">
                  <div className="text-slate-400">Yield on Cost (YoC)</div>
                  <div className="text-base font-extrabold text-purple-300 mt-0.5 tabular-nums">
                    {Number(overview.yieldOnCostPercent).toFixed(2)}% a.a.
                  </div>
                </div>
              </div>

              <div className="p-4 rounded-xl bg-slate-950/80 border border-slate-800 space-y-2">
                <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
                  <span className="font-semibold text-white">
                    Seus proventos já pagam{' '}
                    <span className="text-emerald-300 font-extrabold">
                      {Number(cov.coveragePercent).toFixed(1)}%
                    </span>{' '}
                    das suas assinaturas em {cov.competence}
                  </span>
                  <span className="text-slate-400 tabular-nums">
                    {hideValues ? MASKED : formatBrl(cov.coveredAmountBrl)} /{' '}
                    {hideValues ? MASKED : formatBrl(cov.subscriptionsTotalBrl)}
                  </span>
                </div>
                <div className="w-full h-2.5 rounded-full bg-slate-800 overflow-hidden">
                  <div
                    className="h-full rounded-full bg-gradient-to-r from-emerald-500 to-teal-400 transition-all"
                    style={{ width: `${covPct}%` }}
                  />
                </div>
                <div className="flex justify-between text-[11px] text-slate-500">
                  <span>
                    Faltam {hideValues ? MASKED : formatBrl(cov.remainingToCoverBrl)} para cobrir 100% das assinaturas
                  </span>
                  <span>Média 12M cobre {Number(cov.averageCoveragePercent).toFixed(1)}%</span>
                </div>
              </div>
            </>
          )
        )}

        {showForm && (
          <form
            onSubmit={handleCreate}
            className="p-4 rounded-xl bg-slate-950/90 border border-emerald-500/30 grid grid-cols-2 sm:grid-cols-4 gap-3 text-xs"
          >
            <input
              type="text"
              placeholder="Ticker (ex: MXRF11)"
              value={ticker}
              onChange={(e) => setTicker(e.target.value.toUpperCase())}
              className="px-3 py-2 rounded-xl bg-slate-900 border border-slate-700 text-white uppercase"
              required
            />
            <select
              value={assetClass}
              onChange={(e) => setAssetClass(e.target.value as AssetClass)}
              className="px-3 py-2 rounded-xl bg-slate-900 border border-slate-700 text-white"
            >
              <option value="FIIS">FIIs</option>
              <option value="STOCKS_BR">Ações BR</option>
              <option value="STOCKS_US">Stocks US</option>
              <option value="REITS">REITs</option>
              <option value="ETFS_US">ETFs US</option>
              <option value="ETFS_BR">ETFs BR</option>
            </select>
            <select
              value={dividendType}
              onChange={(e) => setDividendType(e.target.value as DividendType)}
              className="px-3 py-2 rounded-xl bg-slate-900 border border-slate-700 text-white"
            >
              <option value="RENDIMENTO">Rendimento</option>
              <option value="DIVIDEND">Dividendo</option>
              <option value="JCP">JCP</option>
              <option value="OTHER">Outro</option>
            </select>
            <select
              value={currency}
              onChange={(e) => setCurrency(e.target.value as CurrencyType)}
              className="px-3 py-2 rounded-xl bg-slate-900 border border-slate-700 text-white"
            >
              <option value="BRL">BRL (R$)</option>
              <option value="USD">USD (US$)</option>
            </select>
            <input
              type="text"
              inputMode="decimal"
              placeholder="Valor (ex: 45.20)"
              value={originalAmount}
              onChange={(e) => {
                if (/^[0-9]*[.,]?[0-9]{0,4}$/.test(e.target.value)) setOriginalAmount(e.target.value);
              }}
              className="px-3 py-2 rounded-xl bg-slate-900 border border-slate-700 text-white"
              required
            />
            <input
              type="date"
              value={paymentDate}
              onChange={(e) => setPaymentDate(e.target.value)}
              className="px-3 py-2 rounded-xl bg-slate-900 border border-slate-700 text-white"
              required
            />
            <select
              value={status}
              onChange={(e) => setStatus(e.target.value as DividendStatus)}
              className="px-3 py-2 rounded-xl bg-slate-900 border border-slate-700 text-white"
            >
              <option value="RECEIVED">Recebido</option>
              <option value="PROVISIONED">Provisionado</option>
            </select>
            <button
              type="submit"
              disabled={saving}
              className="px-4 py-2 rounded-xl bg-emerald-500 hover:bg-emerald-400 text-slate-950 font-bold disabled:opacity-50"
            >
              {saving ? 'Salvando...' : 'Salvar'}
            </button>
          </form>
        )}

        {overview && overview.entries.length > 0 && (
          <div className="overflow-x-auto border border-slate-800/80 rounded-xl">
            <table className="w-full text-left text-xs">
              <thead className="bg-slate-950/70 text-slate-400 text-[10px] uppercase">
                <tr>
                  <th className="py-2.5 px-3">Ativo</th>
                  <th className="py-2.5 px-3">Tipo</th>
                  <th className="py-2.5 px-3">Data</th>
                  <th className="py-2.5 px-3 text-right">Valor BRL</th>
                  <th className="py-2.5 px-3 text-center">Status</th>
                  <th className="py-2.5 px-3 text-right">Ação</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/70">
                {overview.entries.map((entry) => (
                  <tr key={entry.id} className="hover:bg-slate-800/30">
                    <td className="py-2.5 px-3 font-bold text-white">{entry.ticker}</td>
                    <td className="py-2.5 px-3 text-slate-300">{entry.dividendType}</td>
                    <td className="py-2.5 px-3 text-slate-400 font-mono">
                      {entry.paymentDate.split('-').reverse().join('/')}
                    </td>
                    <td className="py-2.5 px-3 text-right font-bold text-emerald-300 tabular-nums">
                      {hideValues ? MASKED : formatBrl(entry.amountBrl)}
                    </td>
                    <td className="py-2.5 px-3 text-center">
                      <span
                        className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[10px] font-bold border ${
                          entry.status === 'RECEIVED'
                            ? 'bg-emerald-500/15 text-emerald-300 border-emerald-500/30'
                            : 'bg-amber-500/15 text-amber-300 border-amber-500/30'
                        }`}
                      >
                        <CalendarCheck className="w-2.5 h-2.5" />
                        {entry.status === 'RECEIVED' ? 'Recebido' : 'Provisionado'}
                      </span>
                    </td>
                    <td className="py-2.5 px-3 text-right">
                      <button
                        type="button"
                        onClick={() => handleDelete(entry.id)}
                        className="p-1 rounded-lg text-slate-400 hover:text-rose-400 hover:bg-rose-500/10"
                        title="Remover"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
};

'use client';

import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  AlertTriangle,
  Brain,
  CheckCircle2,
  CopyPlus,
  Edit3,
  Plus,
  RefreshCw,
  Repeat,
  ShieldAlert,
  Trash2,
  Wallet
} from 'lucide-react';
import {
  BudgetAlertLevel,
  CashFlowEntry,
  CashFlowEntryRequest,
  CashFlowEntryType,
  CashFlowHistoryResponse,
  CashFlowInstallmentBatchRequest,
  CashFlowSummary
} from '../types';
import {
  cloneRecurringCashFlowEntries,
  createCashFlowEntry,
  createCashFlowInstallments,
  deleteCashFlowEntry,
  deleteCashFlowInstallmentGroup,
  fetchCashFlowHistory,
  fetchCashFlowSummary,
  updateCashFlowEntry
} from '../services/api';
import { formatBrl } from '../utils/formatters';
import { CashFlowEntryModal } from './CashFlowEntryModal';
import { CashFlowHistoryChart } from './CashFlowHistoryChart';
import { PurchaseSimulatorModal } from './PurchaseSimulatorModal';

interface CashFlowPanelProps {
  competence?: string;
  onCompetenceChange?: (competence: string) => void;
  hideValues?: boolean;
  refreshSignal?: number;
  onNotify: (type: 'success' | 'error', text: string) => void;
}

const MASKED = 'R$ ••••••';

function getCurrentCompetence(): string {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, '0');
  return `${y}-${m}`;
}

const TYPE_LABELS: Record<CashFlowEntryType, { label: string; badge: string }> = {
  INCOME: { label: 'Receita', badge: 'bg-emerald-500/15 text-emerald-300 border-emerald-500/30' },
  FIXED_EXPENSE: { label: 'Fixa', badge: 'bg-sky-500/15 text-sky-300 border-sky-500/30' },
  SUBSCRIPTION: { label: 'Assinatura', badge: 'bg-purple-500/15 text-purple-300 border-purple-500/30' },
  VARIABLE_EXPENSE: { label: 'Variável', badge: 'bg-amber-500/15 text-amber-300 border-amber-500/30' }
};

const ALERT_STYLES: Record<BudgetAlertLevel, string> = {
  HEALTHY: 'bg-emerald-500/10 border-emerald-500/35 text-emerald-200',
  WARNING: 'bg-amber-500/10 border-amber-500/35 text-amber-200',
  CRITICAL: 'bg-orange-500/15 border-orange-500/40 text-orange-200',
  EXCEEDED: 'bg-rose-500/15 border-rose-500/45 text-rose-200'
};

export const CashFlowPanel: React.FC<CashFlowPanelProps> = ({
  competence: controlledCompetence,
  onCompetenceChange,
  hideValues = false,
  refreshSignal = 0,
  onNotify
}) => {
  const [internalCompetence, setInternalCompetence] = useState<string>(getCurrentCompetence);
  const competence = controlledCompetence ?? internalCompetence;
  const setCompetence = (next: string) => {
    setInternalCompetence(next);
    onCompetenceChange?.(next);
  };
  const [summary, setSummary] = useState<CashFlowSummary | null>(null);
  const [history, setHistory] = useState<CashFlowHistoryResponse | null>(null);
  const [loading, setLoading] = useState<boolean>(true);
  const [error, setError] = useState<string>('');
  const [typeFilter, setTypeFilter] = useState<'ALL' | CashFlowEntryType>('ALL');
  const [isEntryModalOpen, setIsEntryModalOpen] = useState(false);
  const [editingEntry, setEditingEntry] = useState<CashFlowEntry | null>(null);
  const [isSimulatorOpen, setIsSimulatorOpen] = useState(false);
  const [cloning, setCloning] = useState(false);
  const [showPortfolio, setShowPortfolio] = useState(true);
  const [deductInvestments, setDeductInvestments] = useState(false);

  const loadCashFlow = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [sumData, histData] = await Promise.all([
        fetchCashFlowSummary(competence, showPortfolio),
        fetchCashFlowHistory(12, competence)
      ]);
      setSummary(sumData);
      setHistory(histData);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Erro ao carregar fluxo mensal.');
    } finally {
      setLoading(false);
    }
  }, [competence, showPortfolio]);

  useEffect(() => {
    loadCashFlow();
  }, [loadCashFlow, refreshSignal]);

  const filteredEntries = useMemo(() => {
    if (!summary) return [];
    if (typeFilter === 'ALL') return summary.entries;
    return summary.entries.filter((e) => e.entryType === typeFilter);
  }, [summary, typeFilter]);

  const handleSaveEntry = async (data: CashFlowEntryRequest, editingId?: number) => {
    if (editingId) {
      await updateCashFlowEntry(editingId, data);
      onNotify('success', 'Lançamento atualizado com sucesso.');
    } else {
      await createCashFlowEntry(data);
      onNotify('success', 'Lançamento adicionado ao fluxo mensal.');
    }
    await loadCashFlow();
  };

  const displayedFreeBalance = summary
    ? deductInvestments
      ? summary.balanceAfterInvestments
      : summary.freeBalance
    : 0;

  const handleSaveInstallments = async (data: CashFlowInstallmentBatchRequest) => {
    const created = await createCashFlowInstallments(data);
    onNotify('success', `Parcelamento lançado em ${created.length} competência(s).`);
    await loadCashFlow();
  };

  const handleDeleteInstallmentGroup = async (entry: CashFlowEntry) => {
    if (!entry.installmentGroupId) return;
    if (!window.confirm(`Excluir TODAS as parcelas de "${entry.description}"?`)) return;
    try {
      await deleteCashFlowInstallmentGroup(entry.installmentGroupId);
      onNotify('success', 'Parcelamento excluído por completo.');
      await loadCashFlow();
    } catch (err: unknown) {
      onNotify('error', err instanceof Error ? err.message : 'Erro ao excluir parcelamento.');
    }
  };

  const handleToggleStatus = async (entry: CashFlowEntry) => {
    try {
      await updateCashFlowEntry(entry.id, {
        competence: entry.competence,
        description: entry.description,
        category: entry.category,
        entryType: entry.entryType,
        amount: entry.amount,
        entryDate: entry.entryDate,
        dueDay: entry.dueDay || undefined,
        status: entry.status === 'PAID' ? 'PENDING' : 'PAID',
        recurring: entry.recurring,
        activeRecurrence: entry.activeRecurrence,
        installmentGroupId: entry.installmentGroupId || undefined,
        installmentNumber: entry.installmentNumber || undefined,
        totalInstallments: entry.totalInstallments || undefined
      });
      await loadCashFlow();
    } catch (err: unknown) {
      onNotify('error', err instanceof Error ? err.message : 'Erro ao alterar status.');
    }
  };

  const handleDeleteEntry = async (entry: CashFlowEntry) => {
    try {
      await deleteCashFlowEntry(entry.id);
      onNotify('success', `Lançamento "${entry.description}" removido.`);
      await loadCashFlow();
    } catch (err: unknown) {
      onNotify('error', err instanceof Error ? err.message : 'Erro ao remover lançamento.');
    }
  };

  const handleCloneRecurring = async () => {
    try {
      setCloning(true);
      const cloned = await cloneRecurringCashFlowEntries(competence);
      if (cloned.length === 0) {
        onNotify('success', 'Nenhuma recorrência nova pendente para importar neste mês.');
      } else {
        onNotify('success', `${cloned.length} recorrência(s) importada(s) do mês anterior.`);
      }
      await loadCashFlow();
    } catch (err: unknown) {
      onNotify('error', err instanceof Error ? err.message : 'Erro ao importar recorrências.');
    } finally {
      setCloning(false);
    }
  };

  return (
    <div className="space-y-6">
      {/* Header & Ações */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 rounded-2xl bg-slate-900/75 border border-slate-800/90 p-5">
        <div className="flex items-center gap-3">
          <div className="p-2.5 rounded-xl bg-emerald-500/15 text-emerald-400">
            <Wallet className="w-5 h-5" />
          </div>
          <div>
            <h2 className="text-base font-bold text-white">
              Fluxo Mensal, Assinaturas &amp; Orçamento
            </h2>
            <p className="text-xs text-slate-400">
              Integrado automaticamente aos aportes da sua carteira na competência selecionada
            </p>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <input
            type="month"
            value={competence}
            onChange={(e) => setCompetence(e.target.value)}
            className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-xs font-semibold text-white focus:outline-none focus:border-emerald-500"
          />

          <button
            type="button"
            onClick={handleCloneRecurring}
            disabled={cloning}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl text-xs font-semibold bg-slate-800 hover:bg-slate-700 text-slate-200 border border-slate-700 disabled:opacity-50"
          >
            <CopyPlus className="w-3.5 h-3.5 text-purple-300" />
            <span>{cloning ? 'Clonando...' : 'Clonar Recorrências'}</span>
          </button>

          <button
            type="button"
            onClick={() => setIsSimulatorOpen(true)}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-semibold bg-indigo-500/20 hover:bg-indigo-500/30 text-indigo-200 border border-indigo-400/35"
          >
            <Brain className="w-3.5 h-3.5" />
            <span>Simulador IA</span>
          </button>

          <button
            type="button"
            onClick={() => {
              setEditingEntry(null);
              setIsEntryModalOpen(true);
            }}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-bold bg-emerald-500 hover:bg-emerald-400 text-slate-950"
          >
            <Plus className="w-3.5 h-3.5 stroke-[2.5]" />
            <span>Novo Lançamento</span>
          </button>
        </div>
      </div>

      <div className="flex flex-wrap items-center gap-4 px-1 text-xs text-slate-300">
        <label className="inline-flex items-center gap-2 cursor-pointer">
          <input
            type="checkbox"
            checked={showPortfolio}
            onChange={(e) => setShowPortfolio(e.target.checked)}
            className="rounded border-slate-700 bg-slate-900 text-emerald-500"
          />
          <span>Exibir aportes da carteira</span>
        </label>
        <label className="inline-flex items-center gap-2 cursor-pointer">
          <input
            type="checkbox"
            checked={deductInvestments}
            onChange={(e) => setDeductInvestments(e.target.checked)}
            className="rounded border-slate-700 bg-slate-900 text-emerald-500"
          />
          <span>Descontar aportes da Sobra Livre</span>
        </label>
      </div>

      {/* Estado de Erro */}
      {error && (
        <div className="rounded-2xl bg-rose-500/10 border border-rose-500/35 p-4 flex items-center justify-between gap-3 text-xs text-rose-200">
          <div className="flex items-center gap-2.5">
            <AlertTriangle className="w-4 h-4 text-rose-400 shrink-0" />
            <span>{error}</span>
          </div>
          <button
            type="button"
            onClick={loadCashFlow}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-rose-500/20 hover:bg-rose-500/30 font-semibold"
          >
            <RefreshCw className="w-3.5 h-3.5" />
            Tentar novamente
          </button>
        </div>
      )}

      {/* Estado de Loading */}
      {loading && !summary ? (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          {[1, 2, 3, 4].map((n) => (
            <div
              key={n}
              className="h-28 rounded-2xl bg-slate-900/70 border border-slate-800 animate-pulse"
            />
          ))}
        </div>
      ) : (
        summary && (
          <>
            {/* Banner de Alerta Progressivo */}
            <div
              className={`rounded-2xl border p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3 ${
                ALERT_STYLES[summary.budgetAlert.level]
              }`}
            >
              <div className="flex items-start sm:items-center gap-3">
                {summary.budgetAlert.level === 'HEALTHY' ? (
                  <CheckCircle2 className="w-5 h-5 shrink-0" />
                ) : (
                  <ShieldAlert className="w-5 h-5 shrink-0" />
                )}
                <div>
                  <div className="text-xs font-bold uppercase tracking-wider">
                    Orçamento: {summary.budgetAlert.level} ({Number(summary.commitmentPercent).toFixed(1)}% comprometido)
                  </div>
                  <p className="text-xs opacity-90 mt-0.5">{summary.budgetAlert.message}</p>
                </div>
              </div>
              <div className="text-xs font-mono shrink-0">
                Taxa de poupança: <strong>{Number(summary.savingsRatePercent).toFixed(1)}%</strong>
              </div>
            </div>

            {/* KPIs do Mês */}
            <div className="grid grid-cols-2 lg:grid-cols-5 gap-3.5">
              <div className="rounded-2xl bg-slate-900/75 border border-slate-800 p-4">
                <div className="text-[11px] text-slate-400">Renda Mensal</div>
                <div className="text-lg font-extrabold text-emerald-300 mt-1 tabular-nums">
                  {hideValues ? MASKED : formatBrl(summary.totalIncome)}
                </div>
              </div>

              <div className="rounded-2xl bg-slate-900/75 border border-slate-800 p-4">
                <div className="text-[11px] text-slate-400">Gastos Totais</div>
                <div className="text-lg font-extrabold text-rose-300 mt-1 tabular-nums">
                  {hideValues ? MASKED : formatBrl(summary.totalExpenses)}
                </div>
                <div className="text-[10px] text-slate-500 mt-0.5 tabular-nums">
                  Fixas {hideValues ? '••' : formatBrl(summary.fixedExpenses)} • Var.{' '}
                  {hideValues ? '••' : formatBrl(summary.variableExpenses)}
                </div>
              </div>

              <div className="rounded-2xl bg-slate-900/75 border border-slate-800 p-4">
                <div className="text-[11px] text-slate-400">Assinaturas</div>
                <div className="text-lg font-extrabold text-purple-300 mt-1 tabular-nums">
                  {hideValues ? MASKED : formatBrl(summary.subscriptionsTotal)}
                </div>
              </div>

              {showPortfolio && (
              <div className="rounded-2xl bg-slate-900/75 border border-slate-800 p-4">
                <div className="text-[11px] text-slate-400">Aportes na Carteira</div>
                <div className="text-lg font-extrabold text-sky-300 mt-1 tabular-nums">
                  {hideValues ? MASKED : formatBrl(summary.totalInvested)}
                </div>
                <div className="text-[10px] text-slate-500 mt-0.5">Compras do mês (data da operação)</div>
              </div>
              )}

              <div className="col-span-2 lg:col-span-1 rounded-2xl bg-slate-900/75 border border-slate-800 p-4">
                <div className="text-[11px] text-slate-400">Sobra Livre</div>
                <div
                  className={`text-lg font-extrabold mt-1 tabular-nums ${
                    displayedFreeBalance >= 0 ? 'text-white' : 'text-rose-400'
                  }`}
                >
                  {hideValues ? MASKED : formatBrl(displayedFreeBalance)}
                </div>
                {showPortfolio && (
                  <div className="text-[10px] text-slate-500 mt-0.5 tabular-nums">
                    {deductInvestments
                      ? 'Após aportes (renda - gastos - aportes)'
                      : `Após aportes: ${hideValues ? '••' : formatBrl(summary.balanceAfterInvestments)}`}
                  </div>
                )}
              </div>
            </div>

            {/* Histórico e Categorias */}
            <CashFlowHistoryChart history={history} hideValues={hideValues} />

            {/* Lista de Lançamentos */}
            <div className="rounded-2xl bg-slate-900/75 border border-slate-800/90 overflow-hidden">
              <div className="p-4 border-b border-slate-800 flex flex-wrap items-center justify-between gap-3">
                <h3 className="text-sm font-bold text-white">
                  Lançamentos de {summary.competence} ({filteredEntries.length})
                </h3>
                <div className="flex flex-wrap gap-1.5">
                  {(['ALL', 'INCOME', 'FIXED_EXPENSE', 'SUBSCRIPTION', 'VARIABLE_EXPENSE'] as const).map(
                    (f) => (
                      <button
                        key={f}
                        type="button"
                        onClick={() => setTypeFilter(f)}
                        className={`px-2.5 py-1 rounded-lg text-[11px] font-semibold border transition ${
                          typeFilter === f
                            ? 'bg-emerald-500/15 text-emerald-300 border-emerald-500/35'
                            : 'bg-slate-950 text-slate-400 border-slate-800 hover:text-white'
                        }`}
                      >
                        {f === 'ALL' ? 'Todos' : TYPE_LABELS[f].label}
                      </button>
                    )
                  )}
                </div>
              </div>

              {filteredEntries.length === 0 ? (
                <div className="p-10 text-center text-xs text-slate-500">
                  Nenhum lançamento encontrado nesta competência. Clique em &ldquo;Novo Lançamento&rdquo; ou
                  &ldquo;Clonar Recorrências&rdquo;.
                </div>
              ) : (
                <div className="overflow-x-auto">
                  <table className="w-full text-left text-xs">
                    <thead className="bg-slate-950/60 text-slate-400 uppercase text-[10px]">
                      <tr>
                        <th className="py-3 px-4">Descrição</th>
                        <th className="py-3 px-3">Categoria</th>
                        <th className="py-3 px-3">Tipo</th>
                        <th className="py-3 px-3">Data</th>
                        <th className="py-3 px-3 text-right">Valor</th>
                        <th className="py-3 px-3 text-center">Status</th>
                        <th className="py-3 px-4 text-right">Ações</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-800/70">
                      {filteredEntries.map((entry) => (
                        <tr key={entry.id} className="hover:bg-slate-800/30">
                          <td className="py-3 px-4 font-semibold text-white">
                            <div className="flex items-center gap-1.5">
                              <span>{entry.description}</span>
                              {entry.installmentGroupId && entry.installmentNumber && entry.totalInstallments && (
                                <span className="px-1.5 py-0.5 rounded-md text-[10px] font-semibold bg-indigo-500/15 text-indigo-300 border border-indigo-400/30">
                                  Parcela {entry.installmentNumber}/{entry.totalInstallments}
                                </span>
                              )}
                              {entry.recurring && (
                                <Repeat
                                  className="w-3 h-3 text-purple-400"
                                  aria-label="Recorrente"
                                />
                              )}
                            </div>
                          </td>
                          <td className="py-3 px-3 text-slate-300">{entry.category}</td>
                          <td className="py-3 px-3">
                            <span
                              className={`inline-flex px-2 py-0.5 rounded-md text-[10px] font-semibold border ${
                                TYPE_LABELS[entry.entryType].badge
                              }`}
                            >
                              {TYPE_LABELS[entry.entryType].label}
                            </span>
                          </td>
                          <td className="py-3 px-3 text-slate-400 font-mono">
                            {entry.entryDate.split('-').reverse().join('/')}
                          </td>
                          <td
                            className={`py-3 px-3 text-right font-bold tabular-nums ${
                              entry.entryType === 'INCOME' ? 'text-emerald-300' : 'text-slate-100'
                            }`}
                          >
                            {hideValues ? MASKED : formatBrl(entry.amount)}
                          </td>
                          <td className="py-3 px-3 text-center">
                            <button
                              type="button"
                              onClick={() => handleToggleStatus(entry)}
                              className={`px-2.5 py-0.5 rounded-full text-[10px] font-bold border ${
                                entry.status === 'PAID'
                                  ? 'bg-emerald-500/15 text-emerald-300 border-emerald-500/30'
                                  : 'bg-amber-500/15 text-amber-300 border-amber-500/30'
                              }`}
                            >
                              {entry.status === 'PAID' ? 'Pago' : 'Pendente'}
                            </button>
                          </td>
                          <td className="py-3 px-4 text-right">
                            <div className="inline-flex items-center gap-1">
                              <button
                                type="button"
                                onClick={() => {
                                  setEditingEntry(entry);
                                  setIsEntryModalOpen(true);
                                }}
                                className="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-slate-800"
                                title="Editar"
                              >
                                <Edit3 className="w-3.5 h-3.5" />
                              </button>
                              <button
                                type="button"
                                onClick={() => handleDeleteEntry(entry)}
                                className="p-1.5 rounded-lg text-slate-400 hover:text-rose-400 hover:bg-rose-500/10"
                                title="Remover"
                              >
                                <Trash2 className="w-3.5 h-3.5" />
                              </button>
                              {entry.installmentGroupId && (
                                <button
                                  type="button"
                                  onClick={() => handleDeleteInstallmentGroup(entry)}
                                  className="px-1.5 py-1 rounded-lg text-[10px] font-semibold text-rose-300 hover:bg-rose-500/10 border border-rose-500/25"
                                  title="Excluir todo o parcelamento"
                                >
                                  Excluir tudo
                                </button>
                              )}
                            </div>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          </>
        )
      )}

      <CashFlowEntryModal
        isOpen={isEntryModalOpen}
        competence={competence}
        editingEntry={editingEntry}
        onClose={() => setIsEntryModalOpen(false)}
        onSave={handleSaveEntry}
        onSaveInstallments={handleSaveInstallments}
      />

      <PurchaseSimulatorModal
        isOpen={isSimulatorOpen}
        defaultCompetence={competence}
        onClose={() => setIsSimulatorOpen(false)}
        onInstallmentsCreated={loadCashFlow}
        onNotify={onNotify}
      />
    </div>
  );
};

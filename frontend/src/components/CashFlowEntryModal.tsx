'use client';

import React, { useEffect, useState } from 'react';
import { AlertCircle, Check, X } from 'lucide-react';
import {
  CashFlowEntry,
  CashFlowEntryRequest,
  CashFlowEntryStatus,
  CashFlowEntryType,
  CashFlowInstallmentBatchRequest,
  InstallmentInterestMode
} from '../types';
import { formatBrl } from '../utils/formatters';
import { formatCompetenceLabel, previewInstallments } from '../utils/installments';

interface CashFlowEntryModalProps {
  isOpen: boolean;
  competence: string;
  editingEntry: CashFlowEntry | null;
  onClose: () => void;
  onSave: (data: CashFlowEntryRequest, editingId?: number) => Promise<void>;
  onSaveInstallments: (data: CashFlowInstallmentBatchRequest) => Promise<void>;
}

const ENTRY_TYPE_OPTIONS: { value: CashFlowEntryType; label: string }[] = [
  { value: 'INCOME', label: 'Receita / Renda' },
  { value: 'FIXED_EXPENSE', label: 'Despesa Fixa' },
  { value: 'SUBSCRIPTION', label: 'Assinatura Recorrente' },
  { value: 'VARIABLE_EXPENSE', label: 'Despesa Variável' }
];

const DEFAULT_CATEGORIES: Record<CashFlowEntryType, string> = {
  INCOME: 'Salário',
  FIXED_EXPENSE: 'Moradia',
  SUBSCRIPTION: 'Assinaturas',
  VARIABLE_EXPENSE: 'Alimentação'
};

export const CashFlowEntryModal: React.FC<CashFlowEntryModalProps> = ({
  isOpen,
  competence,
  editingEntry,
  onClose,
  onSave,
  onSaveInstallments
}) => {
  const [description, setDescription] = useState('');
  const [category, setCategory] = useState('Moradia');
  const [entryType, setEntryType] = useState<CashFlowEntryType>('FIXED_EXPENSE');
  const [amount, setAmount] = useState('');
  const [entryDate, setEntryDate] = useState(`${competence}-01`);
  const [dueDay, setDueDay] = useState('5');
  const [status, setStatus] = useState<CashFlowEntryStatus>('PENDING');
  const [recurring, setRecurring] = useState(false);
  const [activeRecurrence, setActiveRecurrence] = useState(true);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [installmentPurchase, setInstallmentPurchase] = useState(false);
  const [installmentCount, setInstallmentCount] = useState('2');
  const [withInterest, setWithInterest] = useState(false);
  const [interestMode, setInterestMode] = useState<InstallmentInterestMode>('MONTHLY_COMPOUND');
  const [interestRate, setInterestRate] = useState('');

  const canInstall = !editingEntry && entryType !== 'INCOME';
  const parsedInstallments = parseInt(installmentCount, 10);
  const parsedRate = parseFloat(interestRate.replace(',', '.'));
  const installmentStartCompetence = entryDate.length >= 7 ? entryDate.slice(0, 7) : competence;
  const preview =
    canInstall && installmentPurchase
      ? previewInstallments(
          parseFloat(amount.replace(',', '.')),
          parsedInstallments,
          withInterest ? interestMode : 'NONE',
          withInterest && !isNaN(parsedRate) ? parsedRate : 0,
          installmentStartCompetence
        )
      : null;

  useEffect(() => {
    if (!isOpen) return;
    if (editingEntry) {
      setDescription(editingEntry.description);
      setCategory(editingEntry.category);
      setEntryType(editingEntry.entryType);
      setAmount(String(editingEntry.amount));
      setEntryDate(editingEntry.entryDate);
      setDueDay(editingEntry.dueDay ? String(editingEntry.dueDay) : '5');
      setStatus(editingEntry.status);
      setRecurring(Boolean(editingEntry.recurring));
      setActiveRecurrence(Boolean(editingEntry.activeRecurrence));
    } else {
      setDescription('');
      setEntryType('FIXED_EXPENSE');
      setCategory('Moradia');
      setAmount('');
      setEntryDate(`${competence}-05`);
      setDueDay('5');
      setStatus('PENDING');
      setRecurring(true);
      setActiveRecurrence(true);
    }
    setInstallmentPurchase(false);
    setInstallmentCount('2');
    setWithInterest(false);
    setInterestMode('MONTHLY_COMPOUND');
    setInterestRate('');
    setError('');
  }, [isOpen, editingEntry, competence]);

  if (!isOpen) return null;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    const parsedAmount = parseFloat(amount.replace(',', '.'));
    if (!description.trim()) {
      setError('Informe a descrição do lançamento.');
      return;
    }
    if (!category.trim()) {
      setError('Informe a categoria.');
      return;
    }
    if (isNaN(parsedAmount) || parsedAmount <= 0) {
      setError('Informe um valor válido maior que zero.');
      return;
    }

    const parsedDueDay = parseInt(dueDay, 10);

    if (canInstall && installmentPurchase) {
      if (!Number.isInteger(parsedInstallments) || parsedInstallments < 2 || parsedInstallments > 48) {
        setError('Informe entre 2 e 48 parcelas.');
        return;
      }
      if (withInterest && (isNaN(parsedRate) || parsedRate <= 0)) {
        setError('Informe uma taxa de juros maior que zero.');
        return;
      }
      try {
        setLoading(true);
        await onSaveInstallments({
          description: description.trim(),
          category: category.trim(),
          totalAmount: Number(parsedAmount.toFixed(2)),
          installments: parsedInstallments,
          startCompetence: installmentStartCompetence,
          dueDay: parseInt(entryDate.slice(8, 10), 10) || undefined,
          status,
          interestMode: withInterest ? interestMode : 'NONE',
          interestRate: withInterest ? Number(parsedRate.toFixed(4)) : 0
        });
        onClose();
      } catch (err: unknown) {
        setError(err instanceof Error ? err.message : 'Erro ao salvar parcelamento.');
      } finally {
        setLoading(false);
      }
      return;
    }

    try {
      setLoading(true);
      await onSave(
        {
          competence: editingEntry ? editingEntry.competence : competence,
          description: description.trim(),
          category: category.trim(),
          entryType,
          amount: Number(parsedAmount.toFixed(2)),
          entryDate,
          dueDay: !isNaN(parsedDueDay) && parsedDueDay >= 1 && parsedDueDay <= 31 ? parsedDueDay : undefined,
          status,
          recurring,
          activeRecurrence: recurring ? activeRecurrence : false,
          installmentGroupId: editingEntry?.installmentGroupId || undefined,
          installmentNumber: editingEntry?.installmentNumber || undefined,
          totalInstallments: editingEntry?.totalInstallments || undefined
        },
        editingEntry?.id
      );
      onClose();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Erro ao salvar lançamento.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/80 backdrop-blur-md">
      <div className="bg-slate-900 border border-slate-800 rounded-2xl w-full max-w-lg overflow-hidden shadow-2xl">
        <div className="flex items-center justify-between px-5 py-4 border-b border-slate-800 bg-slate-950/40">
          <div>
            <h3 className="text-base font-bold text-white">
              {editingEntry ? 'Editar Lançamento' : 'Novo Lançamento no Fluxo Mensal'}
            </h3>
            <p className="text-[11px] text-slate-400 mt-0.5">Competência: {competence}</p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-slate-800"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {error && (
          <div className="mx-5 mt-4 p-3 bg-rose-500/10 border border-rose-500/30 text-rose-300 text-xs rounded-xl flex items-start gap-2">
            <AlertCircle className="w-4 h-4 shrink-0 mt-0.5 text-rose-400" />
            <span>{error}</span>
          </div>
        )}

        <form onSubmit={handleSubmit} className="p-5 space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label className="block text-[11px] font-semibold text-slate-400 mb-1">Tipo</label>
              <select
                value={entryType}
                onChange={(e) => {
                  const nextType = e.target.value as CashFlowEntryType;
                  setEntryType(nextType);
                  if (!editingEntry) {
                    setCategory(DEFAULT_CATEGORIES[nextType]);
                    setRecurring(nextType === 'FIXED_EXPENSE' || nextType === 'SUBSCRIPTION');
                  }
                }}
                className="w-full px-3 py-2 bg-slate-950 border border-slate-800 rounded-xl text-xs text-white focus:outline-none focus:border-emerald-500"
              >
                {ENTRY_TYPE_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="block text-[11px] font-semibold text-slate-400 mb-1">Categoria</label>
              <input
                type="text"
                value={category}
                onChange={(e) => setCategory(e.target.value)}
                placeholder="Ex: Moradia, Assinaturas, Lazer"
                className="w-full px-3 py-2 bg-slate-950 border border-slate-800 rounded-xl text-xs text-white focus:outline-none focus:border-emerald-500"
                required
              />
            </div>
          </div>

          <div>
            <label className="block text-[11px] font-semibold text-slate-400 mb-1">Descrição</label>
            <input
              type="text"
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Ex: Salário, Aluguel, Spotify, Mercado..."
              className="w-full px-3 py-2 bg-slate-950 border border-slate-800 rounded-xl text-xs text-white focus:outline-none focus:border-emerald-500"
              required
            />
          </div>

          <div className="grid grid-cols-2 sm:grid-cols-3 gap-3">
            <div>
              <label className="block text-[11px] font-semibold text-slate-400 mb-1">Valor (R$)</label>
              <input
                type="text"
                inputMode="decimal"
                value={amount}
                onChange={(e) => {
                  if (/^[0-9]*[.,]?[0-9]{0,2}$/.test(e.target.value)) setAmount(e.target.value);
                }}
                placeholder="0.00"
                className="w-full px-3 py-2 bg-slate-950 border border-slate-800 rounded-xl text-xs text-white tabular-nums focus:outline-none focus:border-emerald-500"
                required
              />
            </div>

            <div>
              <label className="block text-[11px] font-semibold text-slate-400 mb-1">Data</label>
              <input
                type="date"
                value={entryDate}
                onChange={(e) => setEntryDate(e.target.value)}
                className="w-full px-3 py-2 bg-slate-950 border border-slate-800 rounded-xl text-xs text-white focus:outline-none focus:border-emerald-500"
                required
              />
            </div>

            <div>
              <label className="block text-[11px] font-semibold text-slate-400 mb-1">Status</label>
              <select
                value={status}
                onChange={(e) => setStatus(e.target.value as CashFlowEntryStatus)}
                className="w-full px-3 py-2 bg-slate-950 border border-slate-800 rounded-xl text-xs text-white focus:outline-none focus:border-emerald-500"
              >
                <option value="PAID">Pago / Recebido</option>
                <option value="PENDING">Pendente</option>
              </select>
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-3 p-3 rounded-xl bg-slate-950/60 border border-slate-800/80">
            <label className="inline-flex items-center gap-2 text-xs text-slate-300 cursor-pointer">
              <input
                type="checkbox"
                checked={recurring}
                onChange={(e) => {
                  setRecurring(e.target.checked);
                  if (e.target.checked) setInstallmentPurchase(false);
                }}
                className="rounded border-slate-700 bg-slate-900 text-emerald-500 focus:ring-emerald-500"
              />
              <span>Recorrente mensal</span>
            </label>

            {canInstall && (
              <label className="inline-flex items-center gap-2 text-xs text-slate-300 cursor-pointer">
                <input
                  type="checkbox"
                  checked={installmentPurchase}
                  onChange={(e) => {
                    setInstallmentPurchase(e.target.checked);
                    if (e.target.checked) setRecurring(false);
                  }}
                  className="rounded border-slate-700 bg-slate-900 text-emerald-500 focus:ring-emerald-500"
                />
                <span>Compra parcelada</span>
              </label>
            )}

            {recurring && (
              <div className="flex items-center gap-3">
                <label className="inline-flex items-center gap-1.5 text-xs text-slate-400">
                  <span>Dia venc.:</span>
                  <input
                    type="number"
                    min={1}
                    max={31}
                    value={dueDay}
                    onChange={(e) => setDueDay(e.target.value)}
                    className="w-14 px-2 py-1 bg-slate-900 border border-slate-700 rounded-lg text-xs text-white text-center"
                  />
                </label>

                <label className="inline-flex items-center gap-1.5 text-xs text-slate-300 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={activeRecurrence}
                    onChange={(e) => setActiveRecurrence(e.target.checked)}
                    className="rounded border-slate-700 bg-slate-900 text-emerald-500"
                  />
                  <span>Ativa</span>
                </label>
              </div>
            )}
          </div>

          {canInstall && installmentPurchase && (
            <div className="p-3 rounded-xl bg-slate-950/60 border border-slate-800/80 space-y-3">
              <div className="flex flex-wrap items-center gap-4">
                <label className="inline-flex items-center gap-2 text-xs text-slate-300">
                  <span>Parcelas (vezes)</span>
                  <input
                    type="number"
                    min={2}
                    max={48}
                    value={installmentCount}
                    onChange={(e) => setInstallmentCount(e.target.value)}
                    className="w-16 px-2 py-1 bg-slate-900 border border-slate-700 rounded-lg text-xs text-white text-center"
                  />
                </label>
                <label className="inline-flex items-center gap-2 text-xs text-slate-300 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={withInterest}
                    onChange={(e) => setWithInterest(e.target.checked)}
                    className="rounded border-slate-700 bg-slate-900 text-emerald-500"
                  />
                  <span>Com juros</span>
                </label>
              </div>

              {withInterest && (
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <select
                    value={interestMode}
                    onChange={(e) => setInterestMode(e.target.value as InstallmentInterestMode)}
                    className="w-full px-3 py-2 bg-slate-900 border border-slate-700 rounded-xl text-xs text-white"
                  >
                    <option value="MONTHLY_COMPOUND">% ao mês (Tabela Price)</option>
                    <option value="TOTAL_PERCENT">% total</option>
                  </select>
                  <input
                    type="text"
                    inputMode="decimal"
                    value={interestRate}
                    onChange={(e) => {
                      if (/^[0-9]*[.,]?[0-9]{0,4}$/.test(e.target.value)) setInterestRate(e.target.value);
                    }}
                    placeholder="Taxa (%)"
                    className="w-full px-3 py-2 bg-slate-900 border border-slate-700 rounded-xl text-xs text-white tabular-nums"
                  />
                </div>
              )}

              {preview && Number.isInteger(parsedInstallments) && parsedInstallments >= 2 ? (
                <div className="rounded-lg bg-emerald-500/10 border border-emerald-500/25 p-3 text-xs text-emerald-100 space-y-1 tabular-nums">
                  <div className="font-bold">
                    {parsedInstallments}x de {formatBrl(preview.otherInstallment)}
                    {preview.firstInstallment !== preview.otherInstallment &&
                      ` (1ª parcela ${formatBrl(preview.firstInstallment)})`}
                  </div>
                  <div>Total final: {formatBrl(preview.total)}</div>
                  {preview.interestPaid > 0 && <div>Juros pagos: {formatBrl(preview.interestPaid)}</div>}
                  <div>
                    Competências: {formatCompetenceLabel(preview.firstCompetence)} até{' '}
                    {formatCompetenceLabel(preview.lastCompetence)}
                  </div>
                </div>
              ) : (
                <div className="text-[11px] text-slate-500">
                  Informe o valor total e o número de parcelas para ver a prévia.
                </div>
              )}
            </div>
          )}

          <div className="pt-2 flex items-center justify-end gap-2.5 border-t border-slate-800/80">
            <button
              type="button"
              onClick={onClose}
              className="px-4 py-2 rounded-xl text-xs font-medium text-slate-400 hover:text-white hover:bg-slate-800"
            >
              Cancelar
            </button>
            <button
              type="submit"
              disabled={loading}
              className="inline-flex items-center gap-1.5 px-5 py-2 rounded-xl text-xs font-semibold bg-emerald-500 hover:bg-emerald-400 text-slate-950 disabled:opacity-50"
            >
              <Check className="w-4 h-4 stroke-[2.5]" />
              <span>{loading ? 'Salvando...' : 'Salvar Lançamento'}</span>
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};

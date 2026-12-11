'use client';

import React, { useEffect, useState } from 'react';
import { AlertCircle, Check, X } from 'lucide-react';
import {
  CashFlowEntry,
  CashFlowEntryRequest,
  CashFlowEntryStatus,
  CashFlowEntryType
} from '../types';

interface CashFlowEntryModalProps {
  isOpen: boolean;
  competence: string;
  editingEntry: CashFlowEntry | null;
  onClose: () => void;
  onSave: (data: CashFlowEntryRequest, editingId?: number) => Promise<void>;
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
  onSave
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
                onChange={(e) => setRecurring(e.target.checked)}
                className="rounded border-slate-700 bg-slate-900 text-emerald-500 focus:ring-emerald-500"
              />
              <span>Recorrente mensal</span>
            </label>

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

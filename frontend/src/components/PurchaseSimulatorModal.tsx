'use client';

import React, { useState } from 'react';
import {
  AlertCircle,
  Brain,
  Calculator,
  CalendarPlus,
  CheckCircle2,
  Lightbulb,
  Loader2,
  X
} from 'lucide-react';
import { PurchaseSimulationResponse } from '../types';
import { createCashFlowInstallments, simulatePurchase } from '../services/api';
import { formatBrl } from '../utils/formatters';

interface PurchaseSimulatorModalProps {
  isOpen: boolean;
  defaultCompetence: string;
  onClose: () => void;
  onInstallmentsCreated: () => Promise<void>;
  onNotify: (type: 'success' | 'error', text: string) => void;
}

export const PurchaseSimulatorModal: React.FC<PurchaseSimulatorModalProps> = ({
  isOpen,
  defaultCompetence,
  onClose,
  onInstallmentsCreated,
  onNotify
}) => {
  const [itemName, setItemName] = useState('');
  const [totalAmount, setTotalAmount] = useState('');
  const [installments, setInstallments] = useState('6');
  const [reason, setReason] = useState('');
  const [startCompetence, setStartCompetence] = useState(defaultCompetence);
  const [category, setCategory] = useState('Compras Parceladas');
  const [simulating, setSimulating] = useState(false);
  const [savingBatch, setSavingBatch] = useState(false);
  const [error, setError] = useState('');
  const [result, setResult] = useState<PurchaseSimulationResponse | null>(null);

  if (!isOpen) return null;

  const handleSimulate = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    const parsedTotal = parseFloat(totalAmount.replace(',', '.'));
    const parsedInstallments = parseInt(installments, 10);

    if (!itemName.trim() || !reason.trim()) {
      setError('Informe o nome do item e o motivo da compra.');
      return;
    }
    if (isNaN(parsedTotal) || parsedTotal <= 0) {
      setError('Informe um valor total válido.');
      return;
    }
    if (isNaN(parsedInstallments) || parsedInstallments < 1 || parsedInstallments > 60) {
      setError('Informe um número de parcelas entre 1 e 60.');
      return;
    }

    try {
      setSimulating(true);
      const res = await simulatePurchase({
        itemName: itemName.trim(),
        totalAmount: Number(parsedTotal.toFixed(2)),
        installments: parsedInstallments,
        reason: reason.trim(),
        startCompetence: startCompetence || defaultCompetence
      });
      setResult(res);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Erro ao simular compra.');
    } finally {
      setSimulating(false);
    }
  };

  const handleConfirmInstallments = async () => {
    if (!result || savingBatch) return;
    try {
      setSavingBatch(true);
      await createCashFlowInstallments({
        description: result.itemName,
        category: category.trim() || 'Compras Parceladas',
        totalAmount: result.totalAmount,
        installments: result.installments,
        startCompetence: startCompetence || defaultCompetence
      });
      await onInstallmentsCreated();
      onNotify(
        'success',
        `${result.installments}x de ${result.itemName} lançadas no orçamento com sucesso!`
      );
      setResult(null);
      setItemName('');
      setTotalAmount('');
      setReason('');
      onClose();
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : 'Erro ao lançar parcelas no orçamento.';
      setError(msg);
      onNotify('error', msg);
    } finally {
      setSavingBatch(false);
    }
  };

  const indexColor =
    result && result.irresponsibilityIndex >= 75
      ? 'text-rose-400 border-rose-500/40 bg-rose-500/15'
      : result && result.irresponsibilityIndex >= 45
        ? 'text-amber-300 border-amber-500/40 bg-amber-500/15'
        : 'text-emerald-300 border-emerald-500/40 bg-emerald-500/15';

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/80 backdrop-blur-md">
      <div className="bg-slate-900 border border-slate-800 rounded-2xl w-full max-w-2xl max-h-[92vh] overflow-y-auto shadow-2xl">
        <div className="flex items-center justify-between px-5 py-4 border-b border-slate-800 bg-slate-950/40">
          <div className="flex items-center gap-2.5">
            <div className="p-2 rounded-xl bg-indigo-500/20 text-indigo-300">
              <Brain className="w-4 h-4" />
            </div>
            <div>
              <h3 className="text-base font-bold text-white">
                Simulador de Compra &amp; Índice de Irresponsabilidade
              </h3>
              <p className="text-[11px] text-slate-400">
                Cálculo exato em BigDecimal + parecer qualitativo antes de assumir parcelas
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-slate-800"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <div className="p-5 space-y-5">
          {error && (
            <div className="p-3 bg-rose-500/10 border border-rose-500/30 text-rose-300 text-xs rounded-xl flex items-start gap-2">
              <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
              <span>{error}</span>
            </div>
          )}

          <form onSubmit={handleSimulate} className="space-y-3.5">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block text-[11px] font-semibold text-slate-400 mb-1">
                  O que você quer comprar?
                </label>
                <input
                  type="text"
                  value={itemName}
                  onChange={(e) => setItemName(e.target.value)}
                  placeholder="Ex: Monitor Ultrawide 34'"
                  className="w-full px-3 py-2 bg-slate-950 border border-slate-800 rounded-xl text-xs text-white focus:outline-none focus:border-indigo-400"
                  required
                />
              </div>

              <div>
                <label className="block text-[11px] font-semibold text-slate-400 mb-1">
                  Categoria no Orçamento
                </label>
                <input
                  type="text"
                  value={category}
                  onChange={(e) => setCategory(e.target.value)}
                  placeholder="Ex: Eletrônicos, Casa"
                  className="w-full px-3 py-2 bg-slate-950 border border-slate-800 rounded-xl text-xs text-white focus:outline-none focus:border-indigo-400"
                />
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
              <div>
                <label className="block text-[11px] font-semibold text-slate-400 mb-1">
                  Valor Total (R$)
                </label>
                <input
                  type="text"
                  inputMode="decimal"
                  value={totalAmount}
                  onChange={(e) => {
                    if (/^[0-9]*[.,]?[0-9]{0,2}$/.test(e.target.value)) setTotalAmount(e.target.value);
                  }}
                  placeholder="2400.00"
                  className="w-full px-3 py-2 bg-slate-950 border border-slate-800 rounded-xl text-xs text-white tabular-nums focus:outline-none focus:border-indigo-400"
                  required
                />
              </div>

              <div>
                <label className="block text-[11px] font-semibold text-slate-400 mb-1">
                  Parcelas (1 a 60)
                </label>
                <input
                  type="number"
                  min={1}
                  max={60}
                  value={installments}
                  onChange={(e) => setInstallments(e.target.value)}
                  className="w-full px-3 py-2 bg-slate-950 border border-slate-800 rounded-xl text-xs text-white tabular-nums focus:outline-none focus:border-indigo-400"
                  required
                />
              </div>

              <div>
                <label className="block text-[11px] font-semibold text-slate-400 mb-1">
                  Competência Inicial
                </label>
                <input
                  type="month"
                  value={startCompetence}
                  onChange={(e) => setStartCompetence(e.target.value)}
                  className="w-full px-3 py-2 bg-slate-950 border border-slate-800 rounded-xl text-xs text-white focus:outline-none focus:border-indigo-400"
                  required
                />
              </div>
            </div>

            <div>
              <label className="block text-[11px] font-semibold text-slate-400 mb-1">
                Motivo / Justificativa da compra
              </label>
              <textarea
                rows={2}
                value={reason}
                onChange={(e) => setReason(e.target.value)}
                placeholder="Ex: Melhorar produtividade no trabalho remoto ou substituir equipamento quebrado"
                className="w-full px-3 py-2 bg-slate-950 border border-slate-800 rounded-xl text-xs text-white focus:outline-none focus:border-indigo-400 resize-y"
                required
              />
            </div>

            <button
              type="submit"
              disabled={simulating}
              className="w-full inline-flex items-center justify-center gap-2 px-4 py-2.5 rounded-xl text-xs font-bold bg-indigo-500 hover:bg-indigo-400 text-white transition disabled:opacity-50"
            >
              {simulating ? (
                <>
                  <Loader2 className="w-4 h-4 animate-spin" />
                  <span>Calculando impacto e consultando IA...</span>
                </>
              ) : (
                <>
                  <Calculator className="w-4 h-4" />
                  <span>Simular Impacto no Orçamento</span>
                </>
              )}
            </button>
          </form>

          {result && (
            <div className="space-y-4 pt-4 border-t border-slate-800">
              <div className="flex flex-wrap items-center justify-between gap-3 p-4 rounded-2xl bg-slate-950/80 border border-slate-800">
                <div>
                  <span className="text-[10px] uppercase tracking-wider font-semibold text-slate-400">
                    {result.aiPowered ? 'Parecer IA + BigDecimal' : 'Parecer Determinístico'}
                  </span>
                  <h4 className="text-base font-bold text-white mt-0.5">{result.verdict}</h4>
                </div>
                <div className={`px-3.5 py-2 rounded-xl border text-center ${indexColor}`}>
                  <div className="text-[10px] uppercase font-semibold">Índice Irresp.</div>
                  <div className="text-xl font-extrabold tabular-nums">
                    {result.irresponsibilityIndex}/100
                  </div>
                </div>
              </div>

              <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5 text-xs">
                <div className="p-3 rounded-xl bg-slate-950/60 border border-slate-800">
                  <div className="text-[10px] text-slate-400">Parcela Mensal</div>
                  <div className="font-bold text-white mt-0.5 tabular-nums">
                    {result.installments}x {formatBrl(result.installmentAmount)}
                  </div>
                </div>
                <div className="p-3 rounded-xl bg-slate-950/60 border border-slate-800">
                  <div className="text-[10px] text-slate-400">Impacto na Renda</div>
                  <div className="font-bold text-amber-300 mt-0.5 tabular-nums">
                    {Number(result.incomeImpactPercent).toFixed(2)}%
                  </div>
                </div>
                <div className="p-3 rounded-xl bg-slate-950/60 border border-slate-800">
                  <div className="text-[10px] text-slate-400">Comprometimento</div>
                  <div className="font-bold text-rose-300 mt-0.5 tabular-nums">
                    {Number(result.projectedCommitmentPercent).toFixed(2)}%
                  </div>
                </div>
                <div className="p-3 rounded-xl bg-slate-950/60 border border-slate-800">
                  <div className="text-[10px] text-slate-400">Sobra Livre Pós-Parcela</div>
                  <div
                    className={`font-bold mt-0.5 tabular-nums ${
                      result.projectedFreeBalance >= 0 ? 'text-emerald-300' : 'text-rose-400'
                    }`}
                  >
                    {formatBrl(result.projectedFreeBalance)}
                  </div>
                </div>
              </div>

              <div className="p-4 rounded-xl bg-slate-950/70 border border-slate-800 space-y-2 text-xs text-slate-200 leading-relaxed">
                <p>{result.analysis}</p>
              </div>

              <div className="p-4 rounded-xl bg-emerald-500/10 border border-emerald-500/30 flex items-start gap-2.5 text-xs text-emerald-100">
                <Lightbulb className="w-4 h-4 text-emerald-400 shrink-0 mt-0.5" />
                <div>
                  <div className="font-bold text-emerald-300 mb-0.5">Sugestão Prática</div>
                  <p className="leading-relaxed">{result.practicalAdvice}</p>
                </div>
              </div>

              <div className="flex items-center justify-end gap-3 pt-2">
                <button
                  type="button"
                  onClick={handleConfirmInstallments}
                  disabled={savingBatch}
                  className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl text-xs font-bold bg-emerald-500 hover:bg-emerald-400 text-slate-950 disabled:opacity-50"
                >
                  {savingBatch ? (
                    <Loader2 className="w-4 h-4 animate-spin" />
                  ) : (
                    <CalendarPlus className="w-4 h-4" />
                  )}
                  <span>
                    {savingBatch
                      ? 'Lançando parcelas...'
                      : `Lançar ${result.installments} Parcelas no Orçamento`}
                  </span>
                </button>
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};

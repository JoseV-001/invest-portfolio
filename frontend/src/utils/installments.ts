import { InstallmentInterestMode } from '../types';

export interface InstallmentPreview {
  firstInstallment: number;
  otherInstallment: number;
  total: number;
  interestPaid: number;
  firstCompetence: string;
  lastCompetence: string;
}

const round2 = (v: number): number => Math.round((v + Number.EPSILON) * 100) / 100;

export function addMonthsToCompetence(competence: string, months: number): string {
  const [y, m] = competence.split('-').map(Number);
  const idx = y * 12 + (m - 1) + months;
  return `${Math.floor(idx / 12)}-${String((idx % 12) + 1).padStart(2, '0')}`;
}

export function formatCompetenceLabel(competence: string): string {
  const [y, m] = competence.split('-');
  return `${m}/${y}`;
}

/** Espelha CashFlowService.calculateInstallmentAmounts (backend e a fonte da verdade ao gravar). */
export function previewInstallments(
  totalAmount: number,
  installments: number,
  mode: InstallmentInterestMode,
  ratePercent: number,
  startCompetence: string
): InstallmentPreview | null {
  if (!(totalAmount > 0) || !Number.isInteger(installments) || installments < 1) return null;
  const rate = Number.isFinite(ratePercent) && ratePercent > 0 ? ratePercent : 0;
  let first: number;
  let other: number;
  let total: number;

  if (mode === 'MONTHLY_COMPOUND' && rate > 0) {
    const i = rate / 100;
    const f = Math.pow(1 + i, installments);
    const pmt = round2((totalAmount * i * f) / (f - 1));
    first = pmt;
    other = pmt;
    total = round2(pmt * installments);
  } else {
    total = mode === 'TOTAL_PERCENT' && rate > 0 ? round2(totalAmount * (1 + rate / 100)) : round2(totalAmount);
    other = round2(total / installments);
    first = round2(other + (total - other * installments));
  }

  return {
    firstInstallment: first,
    otherInstallment: other,
    total,
    interestPaid: round2(Math.max(0, total - round2(totalAmount))),
    firstCompetence: startCompetence,
    lastCompetence: addMonthsToCompetence(startCompetence, installments - 1)
  };
}
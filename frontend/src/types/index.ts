export type AssetClass =
  | 'STOCKS_BR'
  | 'FIIS'
  | 'ETFS_BR'
  | 'STOCKS_US'
  | 'REITS'
  | 'ETFS_US'
  | 'CRYPTO'
  | 'CASH';

export type MarketType = 'B3' | 'NYSE' | 'NASDAQ' | 'CRYPTO';
export type CurrencyType = 'BRL' | 'USD';
export type TransactionType = 'BUY' | 'SELL' | 'DIVIDEND' | 'JCP' | 'SPLIT' | 'REVERSE_SPLIT' | 'AMORTIZATION';

export interface AssetPosition {
  assetId: number;
  ticker: string;
  name: string;
  assetClass: AssetClass;
  market: MarketType;
  currency: CurrencyType;
  quantity: number;
  averagePrice: number;
  currentPrice: number;
  totalInvested: number;
  currentGrossValue: number;
  totalInvestedBrl: number;
  currentGrossValueBrl: number;
  profitLossBrl: number;
  returnRatePercent: number;
  portfolioSharePercent: number;
  fixedIncome?: boolean;
  issuer?: string;
  cdiPercentage?: number;
  purchaseDate?: string;
  netValueBrl?: number;
  iofAmountBrl?: number;
  irAmountBrl?: number;
  irRatePercent?: number;
}

export interface PortfolioSummary {
  portfolioId: number;
  portfolioName: string;
  currentUsdBrlRate: number;
  lastUpdatedAt?: string;
  totalInvestedBrl: number;
  totalGrossEquityBrl: number;
  totalGrossEquityUsd?: number;
  totalProfitLossBrl: number;
  totalReturnPercent: number;
  totalEquityB3Brl: number;
  totalEquityNomadUsd: number;
  totalEquityNomadBrl: number;
  positions: AssetPosition[];
  allocationByClassPercent: Record<AssetClass, number>;
  allocationByClassBrl?: Partial<Record<AssetClass, number>>;
}

export interface TransactionRequest {
  portfolioId: number;
  ticker: string;
  assetName?: string;
  assetClass?: AssetClass;
  market?: MarketType;
  type: TransactionType;
  quantity: number;
  unitPrice?: number;
  fees?: number;
  currency: CurrencyType;
  exchangeRate?: number;
  transactionDate: string;
  broker: string;
  notes?: string;
  issuer?: string;
  cdiPercentage?: number;
  purchaseDate?: string;
  investedAmount?: number;
}

export interface PositionUpdateRequest {
  quantity: number;
  averagePrice: number;
  assetName?: string;
  assetClass?: AssetClass;
  market?: MarketType;
  broker?: string;
  notes?: string;
}

export interface QuoteLookupResponse {
  ticker: string;
  name: string;
  price: number;
  currency: CurrencyType;
  market: MarketType;
  assetClass: AssetClass;
  timestamp?: string;
}

export interface TransactionResponse {
  id: number;
  portfolioId: number;
  ticker: string;
  assetName: string;
  type: TransactionType;
  quantity: number;
  unitPrice: number;
  fees: number;
  totalAmount: number;
  currency: CurrencyType;
  exchangeRateOnDate: number;
  transactionDate: string;
  broker: string;
  notes?: string;
  issuer?: string;
  cdiPercentage?: number;
  purchaseDate?: string;
  investedAmount?: number;
}

export interface AllocationTarget {
  assetClass: AssetClass;
  targetPercentage: number;
  currentPercentage: number;
  currentValueBrl: number;
  deviationPercent: number;
}

export interface AllocationTargetInput {
  assetClass: AssetClass;
  targetPercentage: number;
}

export interface RebalanceItem {
  assetClass: AssetClass;
  currentPercentage: number;
  targetPercentage: number;
  currentValueBrl: number;
  projectedValueBrl: number;
  projectedPercentage: number;
  suggestedAmountBrl: number;
  suggestedAmountUsd: number;
  suggestedTickers: string[];
}

export interface RebalanceSuggestion {
  contributionBrl: number;
  usdBrlRate: number;
  totalCurrentEquityBrl: number;
  projectedTotalEquityBrl: number;
  items: RebalanceItem[];
}

export interface MonthlyDividend {
  month: string;
  label: string;
  totalBrl: number;
  fromBrl: number;
  fromUsdInBrl: number;
  paymentsCount: number;
}

export interface AssetDividend {
  ticker: string;
  assetName: string;
  assetClass: AssetClass;
  currency: CurrencyType;
  totalReceivedNative: number;
  totalReceivedBrl: number;
  paymentsCount: number;
  yieldOnCostPercent: number;
  lastPaymentDate?: string;
}

export interface DividendSummary {
  totalReceivedBrl: number;
  currentMonthBrl: number;
  last12MonthsBrl: number;
  monthlyAverageBrl: number;
  portfolioYieldOnCostPercent: number;
  monthlyHistory: MonthlyDividend[];
  byAsset: AssetDividend[];
}

export interface PortfolioEvolutionPoint {
  date: string;
  label: string;
  investedBrl: number;
  grossEquityBrl: number;
  profitLossBrl: number;
  returnPercent: number;
}

export interface AiChatTurn {
  role: 'user' | 'assistant';
  content: string;
}

export interface AiChatResponse {
  reply: string;
  model: string;
}

export interface AiAnalysisSummary {
  marketReport?: string;
  sentimentReport?: string;
  newsReport?: string;
  fundamentalsReport?: string;
  investmentPlan?: string;
  traderInvestmentPlan?: string;
  bullHistory?: string;
  bearHistory?: string;
  riskHistory?: string;
}

export interface AiAnalysisResponse {
  ticker: string;
  date: string;
  analysts: string[];
  model?: string;
  finalRating: string;
  finalTradeDecision: string;
  summary?: AiAnalysisSummary;
}

export type CashFlowEntryType =
  | 'INCOME'
  | 'FIXED_EXPENSE'
  | 'SUBSCRIPTION'
  | 'VARIABLE_EXPENSE';

export type CashFlowEntryStatus = 'PAID' | 'PENDING';

export type BudgetAlertLevel = 'HEALTHY' | 'WARNING' | 'CRITICAL' | 'EXCEEDED';

export interface CashFlowEntry {
  id: number;
  competence: string;
  description: string;
  category: string;
  entryType: CashFlowEntryType;
  amount: number;
  entryDate: string;
  dueDay?: number | null;
  status: CashFlowEntryStatus;
  recurring: boolean;
  activeRecurrence: boolean;
  installmentGroupId?: string | null;
  installmentNumber?: number | null;
  totalInstallments?: number | null;
  createdAt?: string;
  updatedAt?: string;
}

export interface CashFlowEntryRequest {
  competence: string;
  description: string;
  category: string;
  entryType: CashFlowEntryType;
  amount: number;
  entryDate: string;
  dueDay?: number;
  status?: CashFlowEntryStatus;
  recurring?: boolean;
  activeRecurrence?: boolean;
  installmentGroupId?: string;
  installmentNumber?: number;
  totalInstallments?: number;
}

export interface CashFlowInstallmentBatchRequest {
  description: string;
  category: string;
  totalAmount: number;
  installments: number;
  startCompetence: string;
  dueDay?: number;
  status?: CashFlowEntryStatus;
  interestMode?: InstallmentInterestMode;
  interestRate?: number;
}

export type InstallmentInterestMode = 'NONE' | 'MONTHLY_COMPOUND' | 'TOTAL_PERCENT';

export interface BudgetAlert {
  level: BudgetAlertLevel;
  message: string;
  commitmentPercent: number;
}

export interface CashFlowCategoryShare {
  category: string;
  totalAmount: number;
  sharePercent: number;
}

export interface CashFlowSummary {
  competence: string;
  totalIncome: number;
  fixedExpenses: number;
  subscriptionsTotal: number;
  variableExpenses: number;
  totalExpenses: number;
  totalInvested: number;
  freeBalance: number;
  balanceAfterInvestments: number;
  savingsRatePercent: number;
  commitmentPercent: number;
  budgetAlert: BudgetAlert;
  categoryBreakdown: CashFlowCategoryShare[];
  entries: CashFlowEntry[];
}

export interface CashFlowHistoryPoint {
  competence: string;
  label: string;
  totalIncome: number;
  totalExpenses: number;
  totalInvested: number;
  freeBalance: number;
}

export interface CashFlowHistoryResponse {
  referenceCompetence: string;
  expensesMoMChangePercent: number;
  investedMoMChangePercent: number;
  categoryDistribution: CashFlowCategoryShare[];
  months: CashFlowHistoryPoint[];
}

export interface PurchaseSimulationRequest {
  itemName: string;
  totalAmount: number;
  installments: number;
  reason: string;
  startCompetence: string;
}

export interface MonthlyCommitmentProjection {
  competence: string;
  estimatedIncome: number;
  existingExpenses: number;
  newInstallment: number;
  projectedTotalExpenses: number;
  projectedCommitmentPercent: number;
  projectedFreeBalance: number;
  alertLevel: BudgetAlertLevel;
}

export interface PurchaseSimulationResponse {
  itemName: string;
  totalAmount: number;
  installments: number;
  installmentAmount: number;
  firstInstallmentAmount: number;
  incomeImpactPercent: number;
  currentFreeBalance: number;
  projectedFreeBalance: number;
  projectedCommitmentPercent: number;
  projectedAlertLevel: BudgetAlertLevel;
  monthlyProjections: MonthlyCommitmentProjection[];
  irresponsibilityIndex: number;
  verdict: string;
  analysis: string;
  practicalAdvice: string;
  aiPowered: boolean;
}

export type DividendType = 'DIVIDEND' | 'JCP' | 'RENDIMENTO' | 'OTHER';
export type DividendStatus = 'RECEIVED' | 'PROVISIONED';

export interface DividendEntry {
  id: number;
  ticker: string;
  assetClass: AssetClass;
  dividendType: DividendType;
  amountBrl: number;
  originalAmount: number;
  currency: CurrencyType;
  paymentDate: string;
  competence: string;
  status: DividendStatus;
}

export interface DividendEntryRequest {
  ticker: string;
  assetClass: AssetClass;
  dividendType: DividendType;
  originalAmount: number;
  currency: CurrencyType;
  paymentDate: string;
  status?: DividendStatus;
}

export interface SubscriptionCoverage {
  competence: string;
  dividendsMonthBrl: number;
  averageMonthlyDividendsBrl: number;
  subscriptionsTotalBrl: number;
  fixedExpensesTotalBrl: number;
  coveredAmountBrl: number;
  remainingToCoverBrl: number;
  coveragePercent: number;
  averageCoveragePercent: number;
}

export interface DividendsOverview {
  competence: string;
  receivedMonthBrl: number;
  provisionedMonthBrl: number;
  last12MonthsBrl: number;
  monthlyAverageBrl: number;
  yieldOnCostPercent: number;
  subscriptionCoverage: SubscriptionCoverage;
  entries: DividendEntry[];
}

export interface BenchmarkPoint {
  competence: string;
  label: string;
  portfolioReturnPercent: number;
  cdiAccumulatedPercent: number;
  usdBrlChangePercent: number;
}

export interface PortfolioBenchmarkResponse {
  months: number;
  portfolioTotalReturnPercent: number;
  cdiTotalReturnPercent: number;
  usdBrlTotalChangePercent: number;
  series: BenchmarkPoint[];
}

export type TerminalDataStatus = 'OK' | 'STALE' | 'ERROR';
export type TerminalRange = '1mo' | '3mo' | '6mo' | '1y';

export interface TerminalSourceStatus {
  source: string;
  status: TerminalDataStatus;
  updatedAt: string | null;
  stale: boolean;
  message: string | null;
}

export interface TerminalMacroIndicator {
  key: string;
  label: string;
  value: number | null;
  unit: string;
  referenceDate: string | null;
  updatedAt: string | null;
  stale: boolean;
  status: TerminalDataStatus;
  errorMessage: string | null;
}

export interface TerminalMacro {
  selicMeta: TerminalMacroIndicator;
  ipca12m: TerminalMacroIndicator;
  ptaxVenda: TerminalMacroIndicator;
}

export interface TerminalAssetRow {
  ticker: string;
  name: string;
  assetClass: string | null;
  market: string | null;
  currency: string | null;
  benchmark: boolean;
  price: number | null;
  previousClose: number | null;
  changePercent: number | null;
  dayHigh: number | null;
  dayLow: number | null;
  volume: number | null;
  quoteDate: string | null;
  quantity: number | null;
  averagePrice: number | null;
  totalValueBrl: number | null;
  profitLossBrl: number | null;
  profitLossPercent: number | null;
  updatedAt: string | null;
  stale: boolean;
  status: TerminalDataStatus;
  errorMessage: string | null;
}

export interface TerminalSnapshotResponse {
  macro: TerminalMacro;
  assets: TerminalAssetRow[];
  sources: TerminalSourceStatus[];
  generatedAt: string;
}

export interface TerminalOhlcPoint {
  date: string;
  open: number;
  high: number;
  low: number;
  close: number;
  volume: number | null;
}

export interface TerminalHistoryResponse {
  ticker: string;
  range: TerminalRange;
  currency: string | null;
  points: TerminalOhlcPoint[];
  periodHigh: number | null;
  periodLow: number | null;
  periodChangePercent: number | null;
  updatedAt: string | null;
  stale: boolean;
  status: TerminalDataStatus;
  source: string;
  errorMessage: string | null;
}

import {
  AiAnalysisResponse,
  AiChatResponse,
  AiChatTurn,
  AllocationTarget,
  AllocationTargetInput,
  AssetClass,
  CashFlowEntry,
  CashFlowEntryRequest,
  CashFlowHistoryResponse,
  CashFlowInstallmentBatchRequest,
  CashFlowSummary,
  CurrencyType,
  DividendEntry,
  DividendEntryRequest,
  DividendsOverview,
  DividendSummary,
  MarketType,
  PortfolioBenchmarkResponse,
  PortfolioEvolutionPoint,
  PortfolioSummary,
  PositionUpdateRequest,
  PurchaseSimulationRequest,
  PurchaseSimulationResponse,
  QuoteLookupResponse,
  RebalanceSuggestion,
  TransactionRequest,
  TransactionResponse
} from '../types';

/**
 * Resolve dinamicamente a URL da API para funcionar tanto em localhost
 * quanto via IP da rede local (LAN) ou domínio customizado no servidor Homelab.
 */
export function resolveApiBaseUrl(): string {
  const configuredUrl = process.env.NEXT_PUBLIC_API_URL?.trim();
  const configuredBackendPort = process.env.NEXT_PUBLIC_BACKEND_PORT?.trim() || '8080';

  if (typeof window !== 'undefined') {
    const browserHost = window.location.hostname || 'localhost';
    const browserProtocol = window.location.protocol || 'http:';

    if (configuredUrl && configuredUrl.startsWith('/')) {
      return configuredUrl.replace(/\/+$/, '');
    }

    if (configuredUrl) {
      try {
        const parsed = new URL(configuredUrl);
        const port = parsed.port || configuredBackendPort;
        const pathname = parsed.pathname && parsed.pathname !== '/' ? parsed.pathname : '/api/v1';
        return `${browserProtocol}//${browserHost}:${port}${pathname}`.replace(/\/+$/, '');
      } catch {
        return `${browserProtocol}//${browserHost}:${configuredBackendPort}/api/v1`;
      }
    }

    return `${browserProtocol}//${browserHost}:${configuredBackendPort}/api/v1`;
  }

  return (configuredUrl || `http://localhost:${configuredBackendPort}/api/v1`).replace(/\/+$/, '');
}

async function extractErrorMessage(res: Response, fallback: string): Promise<string> {
  try {
    const body = await res.json();
    if (body && typeof body.message === 'string' && body.message.trim()) {
      return body.message;
    }
  } catch {
    // ignore json parse error
  }
  return `${fallback} (${res.status})`;
}

export async function fetchPortfolioSummary(
  portfolioId: number = 1,
  refresh: boolean = false
): Promise<PortfolioSummary> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/portfolios/${portfolioId}/summary?refresh=${refresh}`, {
    cache: 'no-store'
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao buscar dados do portfólio'));
  }
  return res.json();
}

export async function createTransaction(data: TransactionRequest): Promise<TransactionResponse> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/transactions`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data)
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao cadastrar lançamento'));
  }
  return res.json();
}

export async function updatePosition(
  portfolioId: number,
  assetId: number,
  data: PositionUpdateRequest
): Promise<PortfolioSummary> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/portfolios/${portfolioId}/positions/${assetId}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data)
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao atualizar posição'));
  }
  return res.json();
}

export async function removePosition(portfolioId: number, assetId: number): Promise<void> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/portfolios/${portfolioId}/positions/${assetId}`, {
    method: 'DELETE'
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao remover investimento'));
  }
}

export async function fetchQuote(
  ticker: string,
  market?: MarketType,
  currency?: CurrencyType,
  assetClass?: AssetClass
): Promise<QuoteLookupResponse> {
  const baseUrl = resolveApiBaseUrl();
  const params = new URLSearchParams();
  if (market) params.set('market', market);
  if (currency) params.set('currency', currency);
  if (assetClass) params.set('assetClass', assetClass);
  params.set('refresh', 'true');
  const query = `?${params.toString()}`;

  const res = await fetch(`${baseUrl}/quotes/${encodeURIComponent(ticker.trim().toUpperCase())}${query}`, {
    cache: 'no-store'
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao buscar cotação'));
  }
  return res.json();
}

export async function fetchUsdRate(): Promise<{ pair: string; rate: number; timestamp?: string }> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/quotes/fx/usd-brl`, {
    cache: 'no-store'
  });
  if (!res.ok) {
    throw new Error('Erro ao buscar cotação de câmbio');
  }
  return res.json();
}

export async function fetchAllocations(portfolioId: number = 1): Promise<AllocationTarget[]> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/portfolios/${portfolioId}/allocations`, {
    cache: 'no-store'
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao buscar metas de alocação'));
  }
  return res.json();
}

export async function updateAllocations(
  portfolioId: number,
  targets: AllocationTargetInput[]
): Promise<AllocationTarget[]> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/portfolios/${portfolioId}/allocations`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ targets })
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao salvar metas de alocação'));
  }
  return res.json();
}

export async function fetchRebalanceSuggestion(
  portfolioId: number,
  amountBrl: number
): Promise<RebalanceSuggestion> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(
    `${baseUrl}/portfolios/${portfolioId}/rebalance?amountBrl=${encodeURIComponent(amountBrl)}`,
    { cache: 'no-store' }
  );
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao calcular sugestão de aporte'));
  }
  return res.json();
}

export async function fetchDividendsSummary(portfolioId: number = 1): Promise<DividendSummary> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/portfolios/${portfolioId}/dividends`, {
    cache: 'no-store'
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao buscar proventos'));
  }
  return res.json();
}

export async function fetchPortfolioEvolution(portfolioId: number = 1): Promise<PortfolioEvolutionPoint[]> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/portfolios/${portfolioId}/evolution`, {
    cache: 'no-store'
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao buscar evolução patrimonial'));
  }
  return res.json();
}

export async function fetchTransactions(portfolioId: number = 1): Promise<TransactionResponse[]> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/transactions/portfolio/${portfolioId}`, {
    cache: 'no-store'
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao buscar histórico de transações'));
  }
  return res.json();
}

export async function deleteTransaction(transactionId: number): Promise<void> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/transactions/${transactionId}`, {
    method: 'DELETE'
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao excluir transação'));
  }
}

export async function createTransactionsBatch(
  requests: TransactionRequest[]
): Promise<TransactionResponse[]> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/transactions/batch`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(requests)
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao importar lote de transações'));
  }
  return res.json();
}

export function getExportPortfolioCsvUrl(portfolioId: number = 1): string {
  return `${resolveApiBaseUrl()}/portfolios/${portfolioId}/export/csv`;
}

export async function sendAiChat(
  portfolioId: number,
  message: string,
  history: AiChatTurn[],
  competence?: string
): Promise<AiChatResponse> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/ai/chat`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      portfolioId,
      message,
      history,
      ...(competence ? { competence } : {})
    })
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao consultar Copiloto IA'));
  }
  return res.json();
}

export async function analyzeTickerWithAi(
  ticker: string,
  options?: { date?: string; analysts?: string[]; fast?: boolean }
): Promise<AiAnalysisResponse> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/ai/analyze/${encodeURIComponent(ticker.trim())}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(options || {})
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, `Erro ao analisar ${ticker} com TradingAgents`));
  }
  return res.json();
}

export async function fetchCashFlowSummary(
  competence: string,
  includePortfolio: boolean = true
): Promise<CashFlowSummary> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(
    `${baseUrl}/cash-flow/summary?competence=${encodeURIComponent(competence)}&includePortfolio=${includePortfolio}`,
    { cache: 'no-store' }
  );
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao carregar resumo do fluxo mensal'));
  }
  return res.json();
}

export async function fetchCashFlowHistory(
  months: number = 12,
  competence?: string
): Promise<CashFlowHistoryResponse> {
  const baseUrl = resolveApiBaseUrl();
  const params = new URLSearchParams({ months: String(months) });
  if (competence) params.set('competence', competence);
  const res = await fetch(`${baseUrl}/cash-flow/history?${params.toString()}`, {
    cache: 'no-store'
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao carregar histórico do fluxo mensal'));
  }
  return res.json();
}

export async function createCashFlowEntry(data: CashFlowEntryRequest): Promise<CashFlowEntry> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/cash-flow`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data)
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao criar lançamento no fluxo mensal'));
  }
  return res.json();
}

export async function updateCashFlowEntry(
  id: number,
  data: CashFlowEntryRequest
): Promise<CashFlowEntry> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/cash-flow/${id}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data)
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao atualizar lançamento no fluxo mensal'));
  }
  return res.json();
}

export async function deleteCashFlowEntry(id: number): Promise<void> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/cash-flow/${id}`, { method: 'DELETE' });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao remover lançamento do fluxo mensal'));
  }
}

export async function deleteCashFlowInstallmentGroup(groupId: string): Promise<void> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/cash-flow/installments/${encodeURIComponent(groupId)}`, {
    method: 'DELETE'
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao excluir parcelamento'));
  }
}

export async function cloneRecurringCashFlowEntries(
  targetCompetence: string
): Promise<CashFlowEntry[]> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(
    `${baseUrl}/cash-flow/clone-recurring?targetCompetence=${encodeURIComponent(targetCompetence)}`,
    { method: 'POST' }
  );
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao clonar recorrências do mês anterior'));
  }
  return res.json();
}

export async function createCashFlowInstallments(
  data: CashFlowInstallmentBatchRequest
): Promise<CashFlowEntry[]> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/cash-flow/installments`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data)
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao lançar parcelas no orçamento'));
  }
  return res.json();
}

export async function simulatePurchase(
  data: PurchaseSimulationRequest
): Promise<PurchaseSimulationResponse> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/cash-flow/simulate-purchase`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data)
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao simular impacto da compra'));
  }
  return res.json();
}

export async function fetchDividendsOverview(competence: string): Promise<DividendsOverview> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(
    `${baseUrl}/dividends/summary?competence=${encodeURIComponent(competence)}`,
    { cache: 'no-store' }
  );
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao carregar agenda de proventos'));
  }
  return res.json();
}

export async function createDividendEntry(data: DividendEntryRequest): Promise<DividendEntry> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/dividends`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data)
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao cadastrar provento'));
  }
  return res.json();
}

export async function deleteDividendEntry(id: number): Promise<void> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/dividends/${id}`, { method: 'DELETE' });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao remover provento'));
  }
}

export async function fetchPortfolioBenchmark(
  months: 6 | 12 = 12,
  portfolioId: number = 1
): Promise<PortfolioBenchmarkResponse> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(
    `${baseUrl}/portfolio/benchmark?portfolioId=${portfolioId}&months=${months}`,
    { cache: 'no-store' }
  );
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao carregar benchmark Carteira vs CDI'));
  }
  return res.json();
}

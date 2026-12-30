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
  TerminalHistoryResponse,
  TerminalRange,
  TerminalSnapshotResponse,
  TransactionRequest,
  TransactionResponse
} from '../types';

export interface AuthUser {
  id: number;
  name: string;
  email: string;
  role: string;
  portfolioId?: number | null;
  mustChangePassword?: boolean;
}

export interface AuthResponse {
  token: string;
  user: AuthUser;
}

export interface AdminUserSummary {
  id: number;
  name: string;
  email: string;
  role: string;
  mustChangePassword?: boolean;
  createdAt: string;
  positionsCount: number;
  cashFlowCount: number;
  lastLoginAt?: string | null;
  lastLoginIp?: string | null;
}

export interface InviteCodeItem {
  id: number;
  code: string;
  label?: string | null;
  maxUses?: number | null;
  usedCount: number;
  expiresAt?: string | null;
  active: boolean;
  status: 'ATIVO' | 'EXPIRADO' | 'ESGOTADO' | 'REVOGADO' | string;
  createdAt: string;
}

export interface AuditLogItem {
  id: number;
  userId?: number | null;
  userEmail?: string | null;
  userName?: string | null;
  action: string;
  details?: string | null;
  ipAddress?: string | null;
  userAgent?: string | null;
  createdAt: string;
}

export interface AdminAuditLogPage {
  items: AuditLogItem[];
  total: number;
  page: number;
  size: number;
}

const AUTH_TOKEN_KEY = 'invest_auth_token';
const AUTH_USER_KEY = 'invest_auth_user';
const IMPERSONATE_USER_KEY = 'invest_impersonate_user';

export function getImpersonateUser(): AuthUser | null {
  if (typeof window === 'undefined') return null;
  try {
    const raw = window.sessionStorage.getItem(IMPERSONATE_USER_KEY);
    return raw ? (JSON.parse(raw) as AuthUser) : null;
  } catch {
    return null;
  }
}

export function setImpersonateUser(user: AuthUser): void {
  if (typeof window === 'undefined') return;
  window.sessionStorage.setItem(IMPERSONATE_USER_KEY, JSON.stringify(user));
}

export function clearImpersonateUser(): void {
  if (typeof window === 'undefined') return;
  window.sessionStorage.removeItem(IMPERSONATE_USER_KEY);
}

export function getAuthToken(): string | null {
  if (typeof window === 'undefined') return null;
  try {
    return window.localStorage.getItem(AUTH_TOKEN_KEY);
  } catch {
    return null;
  }
}

export function getStoredUser(): AuthUser | null {
  if (typeof window === 'undefined') return null;
  try {
    const raw = window.localStorage.getItem(AUTH_USER_KEY);
    return raw ? (JSON.parse(raw) as AuthUser) : null;
  } catch {
    return null;
  }
}

export function setAuthSession(auth: AuthResponse): void {
  if (typeof window === 'undefined') return;
  window.localStorage.setItem(AUTH_TOKEN_KEY, auth.token);
  window.localStorage.setItem(AUTH_USER_KEY, JSON.stringify(auth.user));
}

export function clearAuthSession(): void {
  if (typeof window === 'undefined') return;
  window.localStorage.removeItem(AUTH_TOKEN_KEY);
  window.localStorage.removeItem(AUTH_USER_KEY);
  window.sessionStorage.removeItem(IMPERSONATE_USER_KEY);
}

/**
 * Usa URL relativa `/api/v1` por padrão para funcionar tanto na LAN quanto via Cloudflare Tunnel
 * através do proxy `rewrites` do Next.js.
 */
export function resolveApiBaseUrl(): string {
  const configuredUrl = process.env.NEXT_PUBLIC_API_URL?.trim();
  if (configuredUrl) {
    return configuredUrl.replace(/\/+$/, '');
  }
  return '/api/v1';
}

async function authFetch(
  input: RequestInfo | URL,
  init: RequestInit = {},
  timeoutMs: number = 15_000
): Promise<Response> {
  const token = getAuthToken();
  const headers = new Headers(init.headers || {});
  if (token && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${token}`);
  }
  const mirrored = getImpersonateUser();
  if (mirrored && mirrored.id != null && Number.isFinite(Number(mirrored.id)) && Number(mirrored.id) > 0) {
    if (!headers.has('X-Impersonate-User-Id')) {
      headers.set('X-Impersonate-User-Id', String(mirrored.id));
    }
  }

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const res = await fetch(input, { ...init, headers, signal: init.signal ?? controller.signal });
    if (res.status === 401 && typeof window !== 'undefined') {
      clearAuthSession();
      if (!window.location.pathname.startsWith('/login')) {
        window.location.replace('/login');
      }
    }
    return res;
  } catch (err: unknown) {
    if (err instanceof DOMException && err.name === 'AbortError') {
      throw new Error('Tempo limite excedido ao comunicar com o servidor. Tente novamente.');
    }
    throw err;
  } finally {
    clearTimeout(timer);
  }
}

export async function loginUser(email: string, password: string): Promise<AuthResponse> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password })
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'E-mail ou senha inválidos'));
  }
  const data = (await res.json()) as AuthResponse;
  setAuthSession(data);
  return data;
}

export async function registerUser(
  name: string,
  email: string,
  password: string,
  inviteCode: string
): Promise<AuthResponse> {
  const baseUrl = resolveApiBaseUrl();
  const res = await fetch(`${baseUrl}/auth/register`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ name, email, password, inviteCode })
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Não foi possível criar a conta'));
  }
  const data = (await res.json()) as AuthResponse;
  setAuthSession(data);
  return data;
}

export async function fetchCurrentUser(): Promise<AuthUser> {
  const baseUrl = resolveApiBaseUrl();
  const res = await authFetch(`${baseUrl}/auth/me`, { cache: 'no-store' });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Sessão expirada'));
  }
  return res.json();
}

export async function fetchAdminUsers(): Promise<AdminUserSummary[]> {
  const baseUrl = resolveApiBaseUrl();
  const res = await authFetch(`${baseUrl}/admin/users`, { cache: 'no-store' });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao carregar usuários'));
  }
  return res.json();
}

export async function fetchAdminLogs(params: {
  userId?: number;
  action?: string;
  q?: string;
  page?: number;
  size?: number;
}): Promise<AdminAuditLogPage> {
  const baseUrl = resolveApiBaseUrl();
  const qs = new URLSearchParams();
  if (params.userId) qs.set('userId', String(params.userId));
  if (params.action) qs.set('action', params.action);
  if (params.q) qs.set('q', params.q);
  qs.set('page', String(params.page ?? 0));
  qs.set('size', String(params.size ?? 50));
  const res = await authFetch(`${baseUrl}/admin/logs?${qs.toString()}`, { cache: 'no-store' });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao carregar logs de auditoria'));
  }
  return res.json();
}

export async function startAdminImpersonation(targetUserId: number): Promise<AuthUser> {
  const baseUrl = resolveApiBaseUrl();
  const res = await authFetch(`${baseUrl}/admin/impersonate/${targetUserId}`, {
    method: 'POST'
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Não foi possível iniciar modo espelho'));
  }
  return res.json();
}

export async function changeMyPassword(currentPassword: string, newPassword: string): Promise<AuthUser> {
  const baseUrl = resolveApiBaseUrl();
  const res = await authFetch(`${baseUrl}/auth/change-password`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ currentPassword, newPassword })
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao alterar senha'));
  }
  const updated = (await res.json()) as AuthUser;
  if (typeof window !== 'undefined') {
    window.localStorage.setItem(AUTH_USER_KEY, JSON.stringify(updated));
  }
  return updated;
}

export async function fetchAdminInvites(): Promise<InviteCodeItem[]> {
  const baseUrl = resolveApiBaseUrl();
  const res = await authFetch(`${baseUrl}/admin/invites`, { cache: 'no-store' });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao carregar códigos de convite'));
  }
  return res.json();
}

export async function createAdminInvite(payload: {
  label?: string;
  expiresInHours?: number | null;
  maxUses?: number | null;
}): Promise<InviteCodeItem> {
  const baseUrl = resolveApiBaseUrl();
  const res = await authFetch(`${baseUrl}/admin/invites`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload)
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao gerar código de convite'));
  }
  return res.json();
}

export async function deleteAdminInvite(id: number): Promise<void> {
  const baseUrl = resolveApiBaseUrl();
  const res = await authFetch(`${baseUrl}/admin/invites/${id}`, { method: 'DELETE' });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao apagar código de convite'));
  }
}

export async function resetAdminUserPassword(
  userId: number,
  temporaryPassword?: string
): Promise<{ temporaryPassword: string }> {
  const baseUrl = resolveApiBaseUrl();
  const res = await authFetch(`${baseUrl}/admin/users/${userId}/reset-password`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(temporaryPassword ? { temporaryPassword } : {})
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao redefinir senha'));
  }
  return res.json();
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
  const res = await authFetch(`${baseUrl}/portfolios/${portfolioId}/summary?refresh=${refresh}`, {
    cache: 'no-store'
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao buscar dados do portfólio'));
  }
  return res.json();
}

export async function createTransaction(data: TransactionRequest): Promise<TransactionResponse> {
  const baseUrl = resolveApiBaseUrl();
  const res = await authFetch(`${baseUrl}/transactions`, {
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
  const res = await authFetch(`${baseUrl}/portfolios/${portfolioId}/positions/${assetId}`, {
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
  const res = await authFetch(`${baseUrl}/portfolios/${portfolioId}/positions/${assetId}`, {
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

  const res = await authFetch(`${baseUrl}/quotes/${encodeURIComponent(ticker.trim().toUpperCase())}${query}`, {
    cache: 'no-store'
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao buscar cotação'));
  }
  return res.json();
}

export async function fetchUsdRate(): Promise<{ pair: string; rate: number; timestamp?: string }> {
  const baseUrl = resolveApiBaseUrl();
  const res = await authFetch(`${baseUrl}/quotes/fx/usd-brl`, {
    cache: 'no-store'
  });
  if (!res.ok) {
    throw new Error('Erro ao buscar cotação de câmbio');
  }
  return res.json();
}

export async function fetchAllocations(portfolioId: number = 1): Promise<AllocationTarget[]> {
  const baseUrl = resolveApiBaseUrl();
  const res = await authFetch(`${baseUrl}/portfolios/${portfolioId}/allocations`, {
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
  const res = await authFetch(`${baseUrl}/portfolios/${portfolioId}/allocations`, {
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
  const res = await authFetch(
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
  const res = await authFetch(`${baseUrl}/portfolios/${portfolioId}/dividends`, {
    cache: 'no-store'
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao buscar proventos'));
  }
  return res.json();
}

export async function fetchPortfolioEvolution(portfolioId: number = 1): Promise<PortfolioEvolutionPoint[]> {
  const baseUrl = resolveApiBaseUrl();
  const res = await authFetch(`${baseUrl}/portfolios/${portfolioId}/evolution`, {
    cache: 'no-store'
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao buscar evolução patrimonial'));
  }
  return res.json();
}

export async function fetchTransactions(portfolioId: number = 1): Promise<TransactionResponse[]> {
  const baseUrl = resolveApiBaseUrl();
  const res = await authFetch(`${baseUrl}/transactions/portfolio/${portfolioId}`, {
    cache: 'no-store'
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao buscar histórico de transações'));
  }
  return res.json();
}

export async function deleteTransaction(transactionId: number): Promise<void> {
  const baseUrl = resolveApiBaseUrl();
  const res = await authFetch(`${baseUrl}/transactions/${transactionId}`, {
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
  const res = await authFetch(`${baseUrl}/transactions/batch`, {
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
  competence?: string,
  model?: string
): Promise<AiChatResponse> {
  const baseUrl = resolveApiBaseUrl();
  const res = await authFetch(
    `${baseUrl}/ai/chat`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        portfolioId,
        message,
        history,
        ...(competence ? { competence } : {}),
        ...(model ? { model } : {})
      })
    },
    180_000
  );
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
  const res = await authFetch(
    `${baseUrl}/ai/analyze/${encodeURIComponent(ticker.trim())}`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(options || {})
    },
    180_000
  );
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
  const res = await authFetch(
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
  const res = await authFetch(`${baseUrl}/cash-flow/history?${params.toString()}`, {
    cache: 'no-store'
  });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao carregar histórico do fluxo mensal'));
  }
  return res.json();
}

export async function createCashFlowEntry(data: CashFlowEntryRequest): Promise<CashFlowEntry> {
  const baseUrl = resolveApiBaseUrl();
  const res = await authFetch(`${baseUrl}/cash-flow`, {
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
  const res = await authFetch(`${baseUrl}/cash-flow/${id}`, {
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
  const res = await authFetch(`${baseUrl}/cash-flow/${id}`, { method: 'DELETE' });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao remover lançamento do fluxo mensal'));
  }
}

export async function deleteCashFlowInstallmentGroup(groupId: string): Promise<void> {
  const baseUrl = resolveApiBaseUrl();
  const res = await authFetch(`${baseUrl}/cash-flow/installments/${encodeURIComponent(groupId)}`, {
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
  const res = await authFetch(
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
  const res = await authFetch(`${baseUrl}/cash-flow/installments`, {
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
  const res = await authFetch(`${baseUrl}/cash-flow/simulate-purchase`, {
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
  const res = await authFetch(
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
  const res = await authFetch(`${baseUrl}/dividends`, {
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
  const res = await authFetch(`${baseUrl}/dividends/${id}`, { method: 'DELETE' });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao remover provento'));
  }
}

export async function fetchPortfolioBenchmark(
  months: 6 | 12 = 12,
  portfolioId: number = 1
): Promise<PortfolioBenchmarkResponse> {
  const baseUrl = resolveApiBaseUrl();
  const res = await authFetch(
    `${baseUrl}/portfolio/benchmark?portfolioId=${portfolioId}&months=${months}`,
    { cache: 'no-store' }
  );
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao carregar benchmark Carteira vs CDI'));
  }
  return res.json();
}

export async function getTerminalSnapshot(force: boolean = false): Promise<TerminalSnapshotResponse> {
  const baseUrl = resolveApiBaseUrl();
  const params = new URLSearchParams();
  if (force) params.set('force', 'true');
  const qs = params.toString();
  const res = await authFetch(`${baseUrl}/terminal/snapshot${qs ? `?${qs}` : ''}`, { cache: 'no-store' });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, 'Erro ao carregar snapshot do Modo Terminal'));
  }
  return res.json();
}

export async function getTerminalHistory(
  ticker: string,
  range: TerminalRange = '3mo',
  force: boolean = false
): Promise<TerminalHistoryResponse> {
  const baseUrl = resolveApiBaseUrl();
  const params = new URLSearchParams({ ticker, range });
  if (force) params.set('force', 'true');
  const res = await authFetch(`${baseUrl}/terminal/history?${params.toString()}`, { cache: 'no-store' });
  if (!res.ok) {
    throw new Error(await extractErrorMessage(res, `Erro ao carregar histórico de ${ticker}`));
  }
  return res.json();
}

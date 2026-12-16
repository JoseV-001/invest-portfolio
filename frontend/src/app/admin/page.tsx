'use client';

import React, { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import {
  Activity,
  ArrowLeft,
  Check,
  Copy,
  Eye,
  KeyRound,
  MessageCircle,
  Plus,
  RefreshCw,
  Search,
  ShieldCheck,
  Ticket,
  Trash2,
  Users,
  X
} from 'lucide-react';
import {
  AdminAuditLogPage,
  AdminUserSummary,
  createAdminInvite,
  deleteAdminInvite,
  fetchAdminInvites,
  fetchAdminLogs,
  fetchAdminUsers,
  fetchCurrentUser,
  getAuthToken,
  InviteCodeItem,
  resetAdminUserPassword,
  setImpersonateUser,
  startAdminImpersonation
} from '../../services/api';

type AdminTab = 'users' | 'invites' | 'logs';

function formatDateTimeBrt(iso?: string | null): string {
  if (!iso) return '—';
  try {
    return new Intl.DateTimeFormat('pt-BR', {
      timeZone: 'America/Sao_Paulo',
      dateStyle: 'short',
      timeStyle: 'medium'
    }).format(new Date(iso));
  } catch {
    return iso;
  }
}

const ACTION_BADGE: Record<string, { label: string; cls: string }> = {
  LOGIN_SUCCESS: { label: 'Login', cls: 'bg-emerald-500/15 text-emerald-300 border-emerald-500/35' },
  LOGIN_FAILED: { label: 'Falha Login', cls: 'bg-rose-500/15 text-rose-300 border-rose-500/35' },
  REGISTER: { label: 'Cadastro', cls: 'bg-sky-500/15 text-sky-300 border-sky-500/35' },
  REGISTER_FAILED: { label: 'Falha Cadastro', cls: 'bg-rose-500/15 text-rose-300 border-rose-500/35' },
  PASSWORD_CHANGED: { label: 'Troca Senha', cls: 'bg-emerald-500/15 text-emerald-300 border-emerald-500/35' },
  ADMIN_PASSWORD_RESET: { label: 'Reset Senha', cls: 'bg-amber-500/15 text-amber-300 border-amber-500/35' },
  INVITE_CREATED: { label: 'Convite +', cls: 'bg-violet-500/15 text-violet-300 border-violet-500/35' },
  INVITE_DELETED: { label: 'Convite -', cls: 'bg-slate-800 text-slate-300 border-slate-700' },
  ASSET_UPSERT: { label: 'Aporte', cls: 'bg-indigo-500/15 text-indigo-300 border-indigo-500/35' },
  ASSET_DELETE: { label: 'Remoção Ativo', cls: 'bg-amber-500/15 text-amber-300 border-amber-500/35' },
  CASHFLOW_CREATE: { label: 'Fluxo +', cls: 'bg-teal-500/15 text-teal-300 border-teal-500/35' },
  CASHFLOW_UPDATE: { label: 'Fluxo Edit', cls: 'bg-cyan-500/15 text-cyan-300 border-cyan-500/35' },
  CASHFLOW_DELETE: { label: 'Fluxo -', cls: 'bg-orange-500/15 text-orange-300 border-orange-500/35' },
  ADMIN_MIRROR_START: { label: 'Espelho', cls: 'bg-violet-500/15 text-violet-300 border-violet-500/35' }
};

const INVITE_STATUS_BADGE: Record<string, string> = {
  ATIVO: 'bg-emerald-500/15 text-emerald-300 border-emerald-500/35',
  EXPIRADO: 'bg-amber-500/15 text-amber-300 border-amber-500/35',
  ESGOTADO: 'bg-slate-800 text-slate-300 border-slate-700',
  REVOGADO: 'bg-rose-500/15 text-rose-300 border-rose-500/35'
};

export default function AdminPage() {
  const router = useRouter();
  const [tab, setTab] = useState<AdminTab>('users');
  const [users, setUsers] = useState<AdminUserSummary[]>([]);
  const [invites, setInvites] = useState<InviteCodeItem[]>([]);
  const [logsPage, setLogsPage] = useState<AdminAuditLogPage | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [copiedKey, setCopiedKey] = useState<string | null>(null);

  // Filters
  const [filterUserId, setFilterUserId] = useState<string>('');
  const [filterAction, setFilterAction] = useState<string>('');
  const [searchQ, setSearchQ] = useState<string>('');
  const [mirroringId, setMirroringId] = useState<number | null>(null);

  // Invite form
  const [inviteLabel, setInviteLabel] = useState('');
  const [inviteMaxUses, setInviteMaxUses] = useState<string>('1');
  const [inviteExpiresHours, setInviteExpiresHours] = useState<string>('24');
  const [creatingInvite, setCreatingInvite] = useState(false);

  // Reset password modal
  const [resetTarget, setResetTarget] = useState<AdminUserSummary | null>(null);
  const [customTempPwd, setCustomTempPwd] = useState('');
  const [generatedTempPwd, setGeneratedTempPwd] = useState<string | null>(null);
  const [resettingPwd, setResettingPwd] = useState(false);

  const copyText = async (key: string, text: string) => {
    try {
      await navigator.clipboard.writeText(text);
      setCopiedKey(key);
      setTimeout(() => setCopiedKey(null), 2000);
    } catch {
      // ignore clipboard error
    }
  };

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [uList, invList, lPage] = await Promise.all([
        fetchAdminUsers(),
        fetchAdminInvites(),
        fetchAdminLogs({
          userId: filterUserId ? Number(filterUserId) : undefined,
          action: filterAction || undefined,
          q: searchQ.trim() || undefined,
          page: 0,
          size: 50
        })
      ]);
      setUsers(uList);
      setInvites(invList);
      setLogsPage(lPage);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Erro ao carregar painel administrativo.');
    } finally {
      setLoading(false);
    }
  }, [filterUserId, filterAction, searchQ]);

  useEffect(() => {
    const token = getAuthToken();
    if (!token) {
      router.replace('/login');
      return;
    }
    fetchCurrentUser()
      .then((u) => {
        if (u.role !== 'ADMIN') {
          router.replace('/');
          return;
        }
        void loadData();
      })
      .catch(() => router.replace('/login'));
  }, [router, loadData]);

  const handleMirror = async (targetUserId: number) => {
    try {
      setMirroringId(targetUserId);
      const target = await startAdminImpersonation(targetUserId);
      setImpersonateUser(target);
      router.push('/');
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Falha ao iniciar espelhamento.');
    } finally {
      setMirroringId(null);
    }
  };

  const handleCreateInvite = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      setCreatingInvite(true);
      setError('');
      await createAdminInvite({
        label: inviteLabel.trim() || undefined,
        maxUses: inviteMaxUses === 'unlimited' ? null : Number(inviteMaxUses),
        expiresInHours: inviteExpiresHours === 'never' ? null : Number(inviteExpiresHours)
      });
      setInviteLabel('');
      await loadData();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Erro ao gerar convite.');
    } finally {
      setCreatingInvite(false);
    }
  };

  const handleDeleteInvite = async (id: number) => {
    try {
      await deleteAdminInvite(id);
      await loadData();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Erro ao apagar convite.');
    }
  };

  const handleResetPassword = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!resetTarget) return;
    try {
      setResettingPwd(true);
      setError('');
      const res = await resetAdminUserPassword(resetTarget.id, customTempPwd.trim() || undefined);
      setGeneratedTempPwd(res.temporaryPassword);
      setCustomTempPwd('');
      await loadData();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Erro ao redefinir senha.');
    } finally {
      setResettingPwd(false);
    }
  };

  const buildWhatsappMessage = (inv: InviteCodeItem) => {
    const origin = typeof window !== 'undefined' ? window.location.origin : '';
    return `Olá${inv.label ? `, ${inv.label}` : ''}! Seu acesso ao InvestPortfolio está pronto.\nAcesse: ${origin}/login\nClique em "Criar Conta" e use o código de convite: ${inv.code}`;
  };

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100">
      <header className="border-b border-slate-800 bg-slate-900/80 backdrop-blur sticky top-0 z-30">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 h-16 flex items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <div className="p-2 rounded-xl bg-violet-500/20 border border-violet-500/40 text-violet-300">
              <ShieldCheck className="w-5 h-5" />
            </div>
            <div>
              <h1 className="text-sm sm:text-base font-bold text-white">Painel Administrativo</h1>
              <p className="text-[11px] text-slate-400">Usuários, Convites, Modo Espelho e Auditoria</p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={() => void loadData()}
              disabled={loading}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs font-semibold text-slate-200 border border-slate-700 disabled:opacity-50"
            >
              <RefreshCw className={`w-3.5 h-3.5 ${loading ? 'animate-spin' : ''}`} />
              Atualizar
            </button>
            <Link
              href="/"
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-emerald-500/15 hover:bg-emerald-500/25 text-xs font-semibold text-emerald-300 border border-emerald-500/35"
            >
              <ArrowLeft className="w-3.5 h-3.5" />
              Voltar à Carteira
            </Link>
          </div>
        </div>
      </header>

      <main className="max-w-7xl mx-auto px-4 sm:px-6 py-6 space-y-6">
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => setTab('users')}
            className={`inline-flex items-center gap-2 px-4 py-2 rounded-xl text-xs font-semibold border transition ${
              tab === 'users'
                ? 'bg-violet-500/15 text-violet-200 border-violet-500/40'
                : 'bg-slate-900/60 text-slate-400 border-slate-800 hover:text-white'
            }`}
          >
            <Users className="w-4 h-4" />
            Usuários ({users.length})
          </button>
          <button
            type="button"
            onClick={() => setTab('invites')}
            className={`inline-flex items-center gap-2 px-4 py-2 rounded-xl text-xs font-semibold border transition ${
              tab === 'invites'
                ? 'bg-violet-500/15 text-violet-200 border-violet-500/40'
                : 'bg-slate-900/60 text-slate-400 border-slate-800 hover:text-white'
            }`}
          >
            <Ticket className="w-4 h-4" />
            Códigos de Convite ({invites.length})
          </button>
          <button
            type="button"
            onClick={() => setTab('logs')}
            className={`inline-flex items-center gap-2 px-4 py-2 rounded-xl text-xs font-semibold border transition ${
              tab === 'logs'
                ? 'bg-violet-500/15 text-violet-200 border-violet-500/40'
                : 'bg-slate-900/60 text-slate-400 border-slate-800 hover:text-white'
            }`}
          >
            <Activity className="w-4 h-4" />
            Logs de Auditoria ({logsPage?.total ?? 0})
          </button>
        </div>

        {error && (
          <div className="p-4 rounded-xl bg-rose-500/10 border border-rose-500/35 text-xs text-rose-200">
            {error}
          </div>
        )}

        {tab === 'users' ? (
          <div className="rounded-2xl bg-slate-900/80 border border-slate-800 overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="bg-slate-950/70 text-slate-400 uppercase text-[10px]">
                <tr>
                  <th className="py-3 px-4">Usuário</th>
                  <th className="py-3 px-3">Role</th>
                  <th className="py-3 px-3">Cadastro</th>
                  <th className="py-3 px-3 text-center">Ativos</th>
                  <th className="py-3 px-3 text-center">Fluxo Mês</th>
                  <th className="py-3 px-3">Último Login / IP</th>
                  <th className="py-3 px-4 text-right">Ações</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/70">
                {users.map((u) => (
                  <tr key={u.id} className="hover:bg-slate-800/30">
                    <td className="py-3 px-4">
                      <div className="font-bold text-white flex items-center gap-2">
                        <span>{u.name}</span>
                        {u.mustChangePassword && (
                          <span className="px-1.5 py-0.5 rounded text-[10px] font-semibold bg-amber-500/15 text-amber-300 border border-amber-500/35">
                            Troca obrigatória no próximo login
                          </span>
                        )}
                      </div>
                      <div className="text-[11px] text-slate-400">{u.email}</div>
                    </td>
                    <td className="py-3 px-3">
                      <span
                        className={`px-2 py-0.5 rounded-md text-[10px] font-bold border ${
                          u.role === 'ADMIN'
                            ? 'bg-violet-500/15 text-violet-300 border-violet-500/35'
                            : 'bg-slate-800 text-slate-300 border-slate-700'
                        }`}
                      >
                        {u.role}
                      </span>
                    </td>
                    <td className="py-3 px-3 text-slate-400 font-mono text-[11px]">
                      {formatDateTimeBrt(u.createdAt)}
                    </td>
                    <td className="py-3 px-3 text-center font-bold text-emerald-300 tabular-nums">
                      {u.positionsCount}
                    </td>
                    <td className="py-3 px-3 text-center font-bold text-sky-300 tabular-nums">
                      {u.cashFlowCount}
                    </td>
                    <td className="py-3 px-3 text-[11px] text-slate-300 font-mono">
                      <div>{formatDateTimeBrt(u.lastLoginAt)}</div>
                      {u.lastLoginIp && <div className="text-slate-500">{u.lastLoginIp}</div>}
                    </td>
                    <td className="py-3 px-4 text-right">
                      <div className="inline-flex items-center gap-1.5">
                        <button
                          type="button"
                          onClick={() => {
                            setResetTarget(u);
                            setCustomTempPwd('');
                            setGeneratedTempPwd(null);
                          }}
                          className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-[11px] font-semibold bg-slate-800 hover:bg-slate-700 text-slate-200 border border-slate-700"
                        >
                          <KeyRound className="w-3.5 h-3.5 text-emerald-400" />
                          Redefinir Senha
                        </button>
                        <button
                          type="button"
                          disabled={mirroringId === u.id}
                          onClick={() => void handleMirror(u.id)}
                          className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-[11px] font-semibold bg-amber-500/15 hover:bg-amber-500/25 text-amber-200 border border-amber-500/35 disabled:opacity-50"
                        >
                          <Eye className="w-3.5 h-3.5" />
                          Espelhar Perfil
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : tab === 'invites' ? (
          <div className="space-y-4">
            <form
              onSubmit={handleCreateInvite}
              className="p-4 rounded-2xl bg-slate-900/80 border border-slate-800 grid grid-cols-1 sm:grid-cols-4 gap-3 items-end"
            >
              <div>
                <label className="block text-[11px] text-slate-400 mb-1">Etiqueta (opcional)</label>
                <input
                  type="text"
                  value={inviteLabel}
                  onChange={(e) => setInviteLabel(e.target.value)}
                  placeholder="Ex: Jorge, Família"
                  className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-xs text-white"
                />
              </div>
              <div>
                <label className="block text-[11px] text-slate-400 mb-1">Limite de Usos</label>
                <select
                  value={inviteMaxUses}
                  onChange={(e) => setInviteMaxUses(e.target.value)}
                  className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-xs text-white"
                >
                  <option value="1">1 uso</option>
                  <option value="5">5 usos</option>
                  <option value="unlimited">Ilimitado</option>
                </select>
              </div>
              <div>
                <label className="block text-[11px] text-slate-400 mb-1">Validade</label>
                <select
                  value={inviteExpiresHours}
                  onChange={(e) => setInviteExpiresHours(e.target.value)}
                  className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-xs text-white"
                >
                  <option value="1">1 hora</option>
                  <option value="24">24 horas</option>
                  <option value="168">7 dias</option>
                  <option value="720">30 dias</option>
                  <option value="never">Sem expiração</option>
                </select>
              </div>
              <button
                type="submit"
                disabled={creatingInvite}
                className="inline-flex items-center justify-center gap-1.5 px-4 py-2 rounded-xl text-xs font-bold bg-emerald-500 hover:bg-emerald-400 text-slate-950 disabled:opacity-50"
              >
                <Plus className="w-4 h-4" />
                Gerar Convite
              </button>
            </form>

            <div className="rounded-2xl bg-slate-900/80 border border-slate-800 overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="bg-slate-950/70 text-slate-400 uppercase text-[10px]">
                  <tr>
                    <th className="py-3 px-4">Código</th>
                    <th className="py-3 px-3">Etiqueta</th>
                    <th className="py-3 px-3">Status</th>
                    <th className="py-3 px-3 text-center">Usos</th>
                    <th className="py-3 px-3">Expira em</th>
                    <th className="py-3 px-4 text-right">Ações</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800/70">
                  {invites.map((inv) => (
                    <tr key={inv.id} className="hover:bg-slate-800/30">
                      <td className="py-3 px-4 font-mono font-bold text-white">{inv.code}</td>
                      <td className="py-3 px-3 text-slate-300">{inv.label || '—'}</td>
                      <td className="py-3 px-3">
                        <span
                          className={`px-2 py-0.5 rounded-md text-[10px] font-bold border ${
                            INVITE_STATUS_BADGE[inv.status] || 'bg-slate-800 text-slate-300 border-slate-700'
                          }`}
                        >
                          {inv.status}
                        </span>
                      </td>
                      <td className="py-3 px-3 text-center font-mono text-slate-300">
                        {inv.usedCount} / {inv.maxUses ?? '∞'}
                      </td>
                      <td className="py-3 px-3 font-mono text-[11px] text-slate-400">
                        {inv.expiresAt ? formatDateTimeBrt(inv.expiresAt) : 'Nunca'}
                      </td>
                      <td className="py-3 px-4 text-right">
                        <div className="inline-flex items-center gap-1.5">
                          <button
                            type="button"
                            onClick={() => void copyText(`code-${inv.id}`, inv.code)}
                            className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-[11px] font-semibold bg-slate-800 hover:bg-slate-700 text-slate-200 border border-slate-700"
                          >
                            {copiedKey === `code-${inv.id}` ? <Check className="w-3.5 h-3.5 text-emerald-400" /> : <Copy className="w-3.5 h-3.5" />}
                            Copiar Código
                          </button>
                          <button
                            type="button"
                            onClick={() => void copyText(`wa-${inv.id}`, buildWhatsappMessage(inv))}
                            className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-[11px] font-semibold bg-emerald-500/15 hover:bg-emerald-500/25 text-emerald-300 border border-emerald-500/35"
                          >
                            {copiedKey === `wa-${inv.id}` ? <Check className="w-3.5 h-3.5" /> : <MessageCircle className="w-3.5 h-3.5" />}
                            WhatsApp
                          </button>
                          <button
                            type="button"
                            onClick={() => void handleDeleteInvite(inv.id)}
                            className="p-1.5 rounded-lg text-slate-400 hover:text-rose-400 hover:bg-rose-500/10"
                            title="Apagar convite"
                          >
                            <Trash2 className="w-3.5 h-3.5" />
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                  {invites.length === 0 && (
                    <tr>
                      <td colSpan={6} className="py-8 text-center text-slate-500">
                        Nenhum código de convite gerado ainda.
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          </div>
        ) : (
          <div className="space-y-4">
            <div className="flex flex-wrap items-center gap-3 p-4 rounded-2xl bg-slate-900/80 border border-slate-800">
              <select
                value={filterUserId}
                onChange={(e) => setFilterUserId(e.target.value)}
                className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-xs text-white"
              >
                <option value="">Todos os usuários</option>
                {users.map((u) => (
                  <option key={u.id} value={String(u.id)}>
                    {u.name} ({u.email})
                  </option>
                ))}
              </select>

              <select
                value={filterAction}
                onChange={(e) => setFilterAction(e.target.value)}
                className="px-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-xs text-white"
              >
                <option value="">Todas as ações</option>
                {Object.entries(ACTION_BADGE).map(([k, v]) => (
                  <option key={k} value={k}>
                    {v.label} ({k})
                  </option>
                ))}
              </select>

              <div className="relative flex-1 min-w-[200px]">
                <Search className="w-3.5 h-3.5 text-slate-500 absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={searchQ}
                  onChange={(e) => setSearchQ(e.target.value)}
                  placeholder="Buscar por IP, e-mail ou detalhe..."
                  className="w-full pl-9 pr-3 py-2 rounded-xl bg-slate-950 border border-slate-700 text-xs text-white"
                />
              </div>
            </div>

            <div className="rounded-2xl bg-slate-900/80 border border-slate-800 overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="bg-slate-950/70 text-slate-400 uppercase text-[10px]">
                  <tr>
                    <th className="py-3 px-4">Data / Hora (BRT)</th>
                    <th className="py-3 px-3">Usuário</th>
                    <th className="py-3 px-3">Ação</th>
                    <th className="py-3 px-3">Detalhes</th>
                    <th className="py-3 px-4">IP</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800/70">
                  {(logsPage?.items || []).map((item) => {
                    const badge = ACTION_BADGE[item.action] || {
                      label: item.action,
                      cls: 'bg-slate-800 text-slate-300 border-slate-700'
                    };
                    return (
                      <tr key={item.id} className="hover:bg-slate-800/30">
                        <td className="py-3 px-4 font-mono text-[11px] text-slate-400 whitespace-nowrap">
                          {formatDateTimeBrt(item.createdAt)}
                        </td>
                        <td className="py-3 px-3">
                          <div className="font-semibold text-white">{item.userName || '—'}</div>
                          <div className="text-[11px] text-slate-400">{item.userEmail || '—'}</div>
                        </td>
                        <td className="py-3 px-3">
                          <span
                            className={`inline-flex px-2 py-0.5 rounded-md text-[10px] font-bold border ${badge.cls}`}
                          >
                            {badge.label}
                          </span>
                        </td>
                        <td className="py-3 px-3 text-slate-200 max-w-md">{item.details || '—'}</td>
                        <td className="py-3 px-4 font-mono text-[11px] text-slate-400">
                          {item.ipAddress || '—'}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>
        )}
      </main>

      {/* Modal Redefinir Senha */}
      {resetTarget && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/80 backdrop-blur-sm">
          <div className="w-full max-w-md rounded-2xl bg-slate-900 border border-slate-800 shadow-2xl overflow-hidden">
            <div className="px-5 py-4 border-b border-slate-800 flex items-center justify-between">
              <div>
                <h3 className="text-sm font-bold text-white">Redefinir Senha</h3>
                <p className="text-[11px] text-slate-400">
                  {resetTarget.name} ({resetTarget.email})
                </p>
              </div>
              <button
                type="button"
                onClick={() => setResetTarget(null)}
                className="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-slate-800"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="p-5 space-y-4">
              {generatedTempPwd ? (
                <div className="space-y-3">
                  <div className="p-3.5 rounded-xl bg-emerald-500/10 border border-emerald-500/35 text-xs text-emerald-200">
                    Senha temporária definida! O usuário será obrigado a trocá-la no próximo login.
                  </div>
                  <div className="flex items-center justify-between gap-2 p-3 rounded-xl bg-slate-950 border border-slate-700 font-mono text-sm text-white">
                    <span>{generatedTempPwd}</span>
                    <button
                      type="button"
                      onClick={() => void copyText('temp-pwd', generatedTempPwd)}
                      className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg text-xs bg-slate-800 hover:bg-slate-700 text-emerald-300"
                    >
                      {copiedKey === 'temp-pwd' ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                      Copiar
                    </button>
                  </div>
                  <button
                    type="button"
                    onClick={() => setResetTarget(null)}
                    className="w-full py-2 rounded-xl text-xs font-bold bg-slate-800 hover:bg-slate-700 text-white"
                  >
                    Fechar
                  </button>
                </div>
              ) : (
                <form onSubmit={handleResetPassword} className="space-y-3.5">
                  <div>
                    <label className="block text-[11px] text-slate-400 mb-1">
                      Senha temporária (deixe em branco para gerar automaticamente)
                    </label>
                    <input
                      type="text"
                      value={customTempPwd}
                      onChange={(e) => setCustomTempPwd(e.target.value)}
                      placeholder="Ex: Temp@1234 (ou deixe vazio)"
                      className="w-full px-3.5 py-2 rounded-xl bg-slate-950 border border-slate-700 text-xs text-white"
                    />
                  </div>
                  <div className="flex justify-end gap-2">
                    <button
                      type="button"
                      onClick={() => setResetTarget(null)}
                      className="px-4 py-2 rounded-xl text-xs text-slate-400 hover:text-white"
                    >
                      Cancelar
                    </button>
                    <button
                      type="submit"
                      disabled={resettingPwd}
                      className="px-4 py-2 rounded-xl text-xs font-bold bg-emerald-500 hover:bg-emerald-400 text-slate-950 disabled:opacity-50"
                    >
                      {resettingPwd ? 'Redefinindo...' : 'Gerar / Definir Senha'}
                    </button>
                  </div>
                </form>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

'use client';

import React, { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import {
  Activity,
  ArrowLeft,
  Eye,
  RefreshCw,
  Search,
  ShieldCheck,
  Users
} from 'lucide-react';
import {
  AdminAuditLogPage,
  AdminUserSummary,
  fetchAdminLogs,
  fetchAdminUsers,
  fetchCurrentUser,
  getAuthToken,
  setImpersonateUser,
  startAdminImpersonation
} from '../../services/api';

type AdminTab = 'users' | 'logs';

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
  ASSET_UPSERT: { label: 'Aporte', cls: 'bg-indigo-500/15 text-indigo-300 border-indigo-500/35' },
  ASSET_DELETE: { label: 'Remoção Ativo', cls: 'bg-amber-500/15 text-amber-300 border-amber-500/35' },
  CASHFLOW_CREATE: { label: 'Fluxo +', cls: 'bg-teal-500/15 text-teal-300 border-teal-500/35' },
  CASHFLOW_UPDATE: { label: 'Fluxo Edit', cls: 'bg-cyan-500/15 text-cyan-300 border-cyan-500/35' },
  CASHFLOW_DELETE: { label: 'Fluxo -', cls: 'bg-orange-500/15 text-orange-300 border-orange-500/35' },
  ADMIN_MIRROR_START: { label: 'Espelho', cls: 'bg-violet-500/15 text-violet-300 border-violet-500/35' }
};

export default function AdminPage() {
  const router = useRouter();
  const [tab, setTab] = useState<AdminTab>('users');
  const [users, setUsers] = useState<AdminUserSummary[]>([]);
  const [logsPage, setLogsPage] = useState<AdminAuditLogPage | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [filterUserId, setFilterUserId] = useState<string>('');
  const [filterAction, setFilterAction] = useState<string>('');
  const [searchQ, setSearchQ] = useState<string>('');
  const [mirroringId, setMirroringId] = useState<number | null>(null);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [uList, lPage] = await Promise.all([
        fetchAdminUsers(),
        fetchAdminLogs({
          userId: filterUserId ? Number(filterUserId) : undefined,
          action: filterAction || undefined,
          q: searchQ.trim() || undefined,
          page: 0,
          size: 50
        })
      ]);
      setUsers(uList);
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
              <p className="text-[11px] text-slate-400">Usuários, Modo Espelho e Auditoria de IPs</p>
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
        <div className="flex items-center gap-2">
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
                      <div className="font-bold text-white">{u.name}</div>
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
                      <button
                        type="button"
                        disabled={mirroringId === u.id}
                        onClick={() => void handleMirror(u.id)}
                        className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-[11px] font-semibold bg-amber-500/15 hover:bg-amber-500/25 text-amber-200 border border-amber-500/35 disabled:opacity-50"
                      >
                        <Eye className="w-3.5 h-3.5" />
                        Espelhar Perfil
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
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
    </div>
  );
}

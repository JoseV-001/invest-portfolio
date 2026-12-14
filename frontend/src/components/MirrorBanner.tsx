'use client';

import React, { useEffect, useState } from 'react';
import { useRouter } from 'next/navigation';
import { Eye, XCircle } from 'lucide-react';
import { AuthUser, clearImpersonateUser, getImpersonateUser } from '../services/api';

export const MirrorBanner: React.FC = () => {
  const router = useRouter();
  const [mirrored, setMirrored] = useState<AuthUser | null>(null);

  useEffect(() => {
    setMirrored(getImpersonateUser());
  }, []);

  if (!mirrored) return null;

  return (
    <div className="bg-amber-500/15 border-b border-amber-500/40 px-4 py-2 text-xs text-amber-100 flex flex-wrap items-center justify-between gap-3">
      <div className="flex items-center gap-2">
        <Eye className="w-4 h-4 text-amber-300 shrink-0" />
        <span>
          <strong>Modo Espelho ativo:</strong> visualizando perfil de{' '}
          <strong>{mirrored.name}</strong> ({mirrored.email}) — <em>Somente Leitura</em>
        </span>
      </div>
      <button
        type="button"
        onClick={() => {
          clearImpersonateUser();
          setMirrored(null);
          router.push('/admin');
        }}
        className="inline-flex items-center gap-1.5 px-3 py-1 rounded-lg bg-amber-500 hover:bg-amber-400 text-slate-950 font-bold text-[11px] transition"
      >
        <XCircle className="w-3.5 h-3.5" />
        Encerrar Espelho
      </button>
    </div>
  );
};

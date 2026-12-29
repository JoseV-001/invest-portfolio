'use client';

import React, { useCallback, useEffect, useState } from 'react';
import { useRouter } from 'next/navigation';
import {
  clearAuthSession,
  fetchCurrentUser,
  getAuthToken,
  getTerminalHistory,
  getTerminalSnapshot
} from '../../services/api';
import { TerminalHistoryResponse, TerminalRange, TerminalSnapshotResponse } from '../../types';
import { MirrorBanner } from '../../components/MirrorBanner';
import { TerminalMacroBar } from '../../components/terminal/TerminalMacroBar';
import { TerminalAssetsList } from '../../components/terminal/TerminalAssetsList';
import { TerminalAreaChart } from '../../components/terminal/TerminalAreaChart';
import { TerminalAssetMetrics } from '../../components/terminal/TerminalAssetMetrics';
import { TerminalStatusFooter } from '../../components/terminal/TerminalStatusFooter';

export default function TerminalPage() {
  const router = useRouter();
  const [authReady, setAuthReady] = useState(false);
  const [snapshot, setSnapshot] = useState<TerminalSnapshotResponse | null>(null);
  const [selectedTicker, setSelectedTicker] = useState<string | null>(null);
  const [range, setRange] = useState<TerminalRange>('3mo');
  const [history, setHistory] = useState<TerminalHistoryResponse | null>(null);
  const [loadingSnapshot, setLoadingSnapshot] = useState(false);
  const [loadingHistory, setLoadingHistory] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const loadSnapshot = useCallback(async (force: boolean = false) => {
    setLoadingSnapshot(true);
    setErrorMsg(null);
    try {
      const data = await getTerminalSnapshot(force);
      setSnapshot(data);
      setSelectedTicker((prev) => {
        if (prev && data.assets.some((a) => a.ticker === prev)) return prev;
        return data.assets[0]?.ticker ?? null;
      });
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Falha ao carregar snapshot do Modo Terminal.');
    } finally {
      setLoadingSnapshot(false);
    }
  }, []);

  const loadHistory = useCallback(async (ticker: string, targetRange: TerminalRange, force: boolean = false) => {
    setLoadingHistory(true);
    try {
      const data = await getTerminalHistory(ticker, targetRange, force);
      setHistory(data);
    } catch (err) {
      setHistory({
        ticker,
        range: targetRange,
        currency: null,
        points: [],
        periodHigh: null,
        periodLow: null,
        periodChangePercent: null,
        updatedAt: null,
        stale: false,
        status: 'ERROR',
        source: 'YAHOO_FINANCE',
        errorMessage: err instanceof Error ? err.message : 'Erro ao consultar histórico.'
      });
    } finally {
      setLoadingHistory(false);
    }
  }, []);

  // Auth guard
  useEffect(() => {
    let active = true;
    const token = getAuthToken();
    if (!token) {
      router.replace('/login');
      return;
    }
    fetchCurrentUser()
      .then(() => {
        if (active) setAuthReady(true);
      })
      .catch(() => {
        clearAuthSession();
        if (active) router.replace('/login');
      });
    return () => {
      active = false;
    };
  }, [router]);

  // Initial snapshot load
  useEffect(() => {
    if (!authReady) return;
    loadSnapshot(false);
  }, [authReady, loadSnapshot]);

  // Load history when ticker or range changes
  useEffect(() => {
    if (!authReady || !selectedTicker) return;
    const selectedAsset = snapshot?.assets.find((a) => a.ticker === selectedTicker);
    if (selectedAsset?.assetClass === 'CASH') {
      setHistory(null);
      return;
    }
    loadHistory(selectedTicker, range, false);
  }, [authReady, selectedTicker, range, snapshot?.assets, loadHistory]);

  const handleManualRefresh = useCallback(() => {
    loadSnapshot(true);
    if (selectedTicker) {
      const selectedAsset = snapshot?.assets.find((a) => a.ticker === selectedTicker);
      if (selectedAsset?.assetClass !== 'CASH') {
        loadHistory(selectedTicker, range, true);
      }
    }
  }, [loadSnapshot, loadHistory, selectedTicker, snapshot?.assets, range]);

  // Keyboard shortcuts (strictly ignores modifiers and focused form inputs)
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.ctrlKey || e.metaKey || e.altKey) return;
      const el = document.activeElement as HTMLElement | null;
      if (
        el &&
        (el.tagName === 'INPUT' ||
          el.tagName === 'TEXTAREA' ||
          el.tagName === 'SELECT' ||
          el.isContentEditable)
      ) {
        return;
      }

      const assets = snapshot?.assets ?? [];
      if (e.key === 'ArrowDown' && assets.length > 0) {
        e.preventDefault();
        const idx = assets.findIndex((a) => a.ticker === selectedTicker);
        const nextIdx = idx < 0 ? 0 : (idx + 1) % assets.length;
        setSelectedTicker(assets[nextIdx].ticker);
      } else if (e.key === 'ArrowUp' && assets.length > 0) {
        e.preventDefault();
        const idx = assets.findIndex((a) => a.ticker === selectedTicker);
        const prevIdx = idx <= 0 ? assets.length - 1 : idx - 1;
        setSelectedTicker(assets[prevIdx].ticker);
      } else if (e.key === '1') {
        setRange('1mo');
      } else if (e.key === '2') {
        setRange('3mo');
      } else if (e.key === '3') {
        setRange('6mo');
      } else if (e.key === '4') {
        setRange('1y');
      } else if (e.key === 'r' || e.key === 'R') {
        e.preventDefault();
        handleManualRefresh();
      }
    };

    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [snapshot?.assets, selectedTicker, handleManualRefresh]);

  if (!authReady) {
    return (
      <div className="min-h-screen bg-black text-amber-400 font-mono flex items-center justify-center text-xs tracking-widest uppercase">
        Inicializando Terminal...
      </div>
    );
  }

  const selectedAsset = snapshot?.assets.find((a) => a.ticker === selectedTicker) ?? null;

  return (
    <div className="min-h-screen lg:h-screen lg:overflow-hidden bg-black text-zinc-100 font-mono flex flex-col">
      <MirrorBanner />

      <TerminalMacroBar
        macro={snapshot?.macro}
        lastGeneratedAt={snapshot?.generatedAt}
        isLoading={loadingSnapshot}
        onRefresh={handleManualRefresh}
      />

      {errorMsg && (
        <div className="px-4 py-2 bg-red-950/30 border-b border-red-500/40 text-xs text-red-300 flex items-center justify-between shrink-0">
          <span>{errorMsg}</span>
          <button
            type="button"
            onClick={() => loadSnapshot(false)}
            className="underline text-amber-400 ml-3"
          >
            Tentar novamente
          </button>
        </div>
      )}

      <main className="flex-1 grid grid-cols-1 lg:grid-cols-[260px_1fr_270px] min-h-0">
        <TerminalAssetsList
          assets={snapshot?.assets ?? []}
          selectedTicker={selectedTicker}
          onSelect={setSelectedTicker}
        />

        <TerminalAreaChart
          asset={selectedAsset}
          history={history}
          range={range}
          isLoading={loadingHistory}
          onRangeChange={setRange}
        />

        <TerminalAssetMetrics asset={selectedAsset} history={history} />
      </main>

      <TerminalStatusFooter sources={snapshot?.sources ?? []} />
    </div>
  );
}

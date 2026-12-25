import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowDownLeft,
  ArrowLeftRight,
  ArrowUpRight,
  ChevronRight,
  Landmark,
  PlusCircle,
  RefreshCw,
  Users,
  Wallet,
} from 'lucide-react';
import { Modal } from '../components/Modal';
import { StatusBanner } from '../components/StatusBanner';
import { useAuth } from '../context/useAuth';
import { financeApi } from '../services/api';
import {
  currentYearMonth,
  formatPaiseToINR,
  formatUtcDate,
  rupeesToPaise,
  splitPaiseDisplay,
} from '../utils/currency';

export function DashboardPage() {
  const { user } = useAuth();
  const [month, setMonth] = useState(() => currentYearMonth());
  const [summary, setSummary] = useState(null);
  const [recentTransactions, setRecentTransactions] = useState([]);
  const [goals, setGoals] = useState([]);
  const [loans, setLoans] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [chartTab, setChartTab] = useState('breakdown');

  const [accountModalOpen, setAccountModalOpen] = useState(false);
  const [accountForm, setAccountForm] = useState({
    name: '',
    accountType: 'BANK',
    initialBalanceRupees: '0',
  });
  const [savingAccount, setSavingAccount] = useState(false);
  const [bannerSuccess, setBannerSuccess] = useState(null);

  const loadDashboard = useCallback(async (targetMonth) => {
    try {
      const [summaryRes, txRes, goalsRes, loansRes] = await Promise.all([
        financeApi.getDashboardSummary(targetMonth),
        financeApi.listTransactions(),
        financeApi.listGoals(),
        financeApi.listLoans(),
      ]);
      setSummary(summaryRes);
      setRecentTransactions((txRes || []).slice(0, 6));
      setGoals((goalsRes || []).slice(0, 3));
      setLoans((loansRes || []).filter((l) => l.status === 'ACTIVE').slice(0, 3));
      setError(null);
    } catch (err) {
      setError(err.message || 'Unable to load financial summary.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const [summaryRes, txRes, goalsRes, loansRes] = await Promise.all([
          financeApi.getDashboardSummary(month),
          financeApi.listTransactions(),
          financeApi.listGoals(),
          financeApi.listLoans(),
        ]);
        if (!active) return;
        setSummary(summaryRes);
        setRecentTransactions((txRes || []).slice(0, 6));
        setGoals((goalsRes || []).slice(0, 3));
        setLoans((loansRes || []).filter((l) => l.status === 'ACTIVE').slice(0, 3));
        setError(null);
      } catch (err) {
        if (!active) return;
        setError(err.message || 'Unable to load financial summary.');
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, [month]);

  const handleCreateAccount = async (e) => {
    e.preventDefault();
    setSavingAccount(true);
    setError(null);
    try {
      const initialBalancePaise = Math.max(
        0,
        Math.round((Number.parseFloat(accountForm.initialBalanceRupees || '0') || 0) * 100),
      );
      await financeApi.createAccount({
        name: accountForm.name.trim(),
        accountType: accountForm.accountType,
        initialBalancePaise,
      });
      setAccountModalOpen(false);
      setAccountForm({ name: '', accountType: 'BANK', initialBalanceRupees: '0' });
      setBannerSuccess('Account created and dashboard summary refreshed.');
      setLoading(true);
      await loadDashboard(month);
    } catch (err) {
      setError(err.message || 'Failed to create account.');
    } finally {
      setSavingAccount(false);
    }
  };

  const firstName = (user?.name || user?.email?.split('@')[0] || 'Investor').split(' ')[0];
  const totalBalance = splitPaiseDisplay(summary?.totalBalancePaise ?? 0);
  const incomeDisplay = splitPaiseDisplay(summary?.monthlyIncomePaise ?? 0);
  const expenseDisplay = splitPaiseDisplay(summary?.monthlyExpensePaise ?? 0);
  const peerNetPaise =
    (summary?.totalLentOutstandingPaise ?? 0) - (summary?.totalBorrowedOutstandingPaise ?? 0);

  const incomePaise = summary?.monthlyIncomePaise ?? 0;
  const expensePaise = summary?.monthlyExpensePaise ?? 0;
  const burnRatio =
    incomePaise > 0 ? Math.min(100, Math.round((expensePaise / incomePaise) * 100)) : expensePaise > 0 ? 100 : 0;

  const breakdown = summary?.categoryBreakdown || [];
  const maxCategoryTotal = breakdown.reduce(
    (max, item) => Math.max(max, item.totalAmountPaise || 0),
    1,
  );

  return (
    <div className="relative flex flex-col gap-6 pb-8">
      <div className="absolute -top-28 left-1/4 w-[480px] h-[260px] bg-primary/10 rounded-full blur-[120px] pointer-events-none" />
      <div className="absolute -top-20 right-8 w-[360px] h-[220px] bg-tertiary-container/15 rounded-full blur-[100px] pointer-events-none" />

      {/* Header Row */}
      <div className="relative z-10 flex flex-col md:flex-row md:items-end justify-between gap-4">
        <div>
          <div className="flex items-center gap-2 text-primary text-[11px] font-semibold uppercase tracking-widest mb-1">
            <span className="w-2 h-2 rounded-full bg-primary animate-pulse" />
            <span>Real-time Telemetry Active</span>
          </div>
          <h1 className="text-2xl sm:text-3xl font-semibold text-on-surface tracking-tight">
            Good evening, {firstName}.
          </h1>
          <p className="text-sm text-on-surface-variant mt-1">
            Net monthly cashflow:{' '}
            <span
              className={`font-semibold tabular-nums ${
                (summary?.netMonthlyCashflowPaise ?? 0) >= 0 ? 'text-primary' : 'text-error'
              }`}
            >
              {formatPaiseToINR(summary?.netMonthlyCashflowPaise ?? 0, { showPlus: true })}
            </span>{' '}
            for <span className="text-on-surface font-medium">{summary?.month || month}</span>.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <input
            type="month"
            aria-label="Filter dashboard month"
            value={month}
            onChange={(e) => {
              if (e.target.value) {
                setLoading(true);
                setMonth(e.target.value);
              }
            }}
            className="h-10 px-3 rounded-lg bg-surface-container-low border border-white/10 text-sm text-on-surface outline-none focus:border-primary"
          />
          <button
            type="button"
            onClick={() => {
              setLoading(true);
              loadDashboard(month);
            }}
            className="h-10 px-3.5 rounded-lg bg-surface-container-low border border-white/10 text-on-surface-variant hover:text-on-surface hover:bg-surface-container-high text-sm font-medium inline-flex items-center gap-1.5 transition-colors"
          >
            <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
            <span>Sync</span>
          </button>
          <button
            type="button"
            onClick={() => setAccountModalOpen(true)}
            className="h-10 px-4 rounded-lg bg-primary text-on-primary hover:bg-primary-fixed hover:text-on-primary-fixed text-sm font-semibold inline-flex items-center gap-1.5 transition-colors shadow-[0_0_16px_-2px_rgba(78,222,163,0.35)]"
          >
            <PlusCircle className="w-4 h-4" />
            <span>Add Account</span>
          </button>
        </div>
      </div>

      <StatusBanner
        error={error}
        success={bannerSuccess}
        onDismiss={() => {
          setError(null);
          setBannerSuccess(null);
        }}
      />

      {/* 4 KPI Cards */}
      <div className="relative z-10 grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
        <div className="bg-surface-container-low border border-white/5 p-5 rounded-xl shadow-md hover:bg-surface-container transition-all flex flex-col justify-between">
          <div>
            <div className="flex items-center justify-between text-on-surface-variant mb-2">
              <span className="text-[11px] font-semibold uppercase tracking-wider">
                Total Net Balance
              </span>
              <span className="p-1.5 rounded-lg bg-surface-container-highest text-primary">
                <Wallet className="w-4 h-4" />
              </span>
            </div>
            <div className="text-3xl font-bold text-on-surface tracking-tight tabular-nums mb-1">
              {totalBalance.prefix}
              <span className="text-lg font-semibold text-on-surface-variant">
                {totalBalance.decimals}
              </span>
            </div>
            <span className="text-xs text-on-surface-variant">
              Across {summary?.accounts?.length ?? 0} tracked account(s)
            </span>
          </div>
          <div className="mt-3 pt-2">
            <svg className="w-full h-8 text-primary overflow-visible" fill="none" viewBox="0 0 100 24">
              <path
                d="M0 20 C20 18, 30 10, 50 12 C70 14, 80 4, 100 2"
                stroke="currentColor"
                strokeLinecap="round"
                strokeWidth="2.2"
              />
              <path
                d="M0 20 C20 18, 30 10, 50 12 C70 14, 80 4, 100 2 L100 24 L0 24 Z"
                fill="currentColor"
                fillOpacity="0.08"
              />
            </svg>
          </div>
        </div>

        <div className="bg-surface-container-low border border-white/5 p-5 rounded-xl shadow-md hover:bg-surface-container transition-all flex flex-col justify-between">
          <div>
            <div className="flex items-center justify-between text-on-surface-variant mb-2">
              <span className="text-[11px] font-semibold uppercase tracking-wider">
                Monthly Cash Inflow
              </span>
              <span className="p-1.5 rounded-lg bg-surface-container-highest text-tertiary">
                <ArrowDownLeft className="w-4 h-4" />
              </span>
            </div>
            <div className="text-3xl font-bold text-on-surface tracking-tight tabular-nums mb-1">
              {incomeDisplay.prefix}
              <span className="text-lg font-semibold text-on-surface-variant">
                {incomeDisplay.decimals}
              </span>
            </div>
            <p className="text-xs text-on-surface-variant">Verified INCOME transactions</p>
          </div>
          <div className="mt-3 flex items-center justify-between bg-surface-container-lowest/70 px-3 py-2 rounded-lg text-xs">
            <span className="text-on-surface-variant">Savings Progress</span>
            <span className="text-primary font-semibold tabular-nums">
              {formatPaiseToINR(summary?.totalGoalSavedPaise ?? 0)}
            </span>
          </div>
        </div>

        <div className="bg-surface-container-low border border-white/5 p-5 rounded-xl shadow-md hover:bg-surface-container transition-all flex flex-col justify-between">
          <div>
            <div className="flex items-center justify-between text-on-surface-variant mb-2">
              <span className="text-[11px] font-semibold uppercase tracking-wider">
                Monthly Cash Outflow
              </span>
              <span className="p-1.5 rounded-lg bg-surface-container-highest text-secondary">
                <ArrowUpRight className="w-4 h-4" />
              </span>
            </div>
            <div className="text-3xl font-bold text-on-surface tracking-tight tabular-nums mb-1">
              {expenseDisplay.prefix}
              <span className="text-lg font-semibold text-on-surface-variant">
                {expenseDisplay.decimals}
              </span>
            </div>
            <div className="flex items-center justify-between text-xs text-on-surface-variant">
              <span>Burn vs Monthly Inflow</span>
              <span className="text-on-surface font-semibold tabular-nums">{burnRatio}%</span>
            </div>
          </div>
          <div className="mt-3 w-full bg-surface-container-highest h-2 rounded-full overflow-hidden">
            <div
              className={`h-full rounded-full transition-all duration-500 ${
                burnRatio > 85 ? 'bg-error' : 'bg-primary'
              }`}
              style={{ width: `${burnRatio}%` }}
            />
          </div>
        </div>

        <div className="bg-surface-container-low border border-white/5 p-5 rounded-xl shadow-md hover:bg-surface-container transition-all flex flex-col justify-between">
          <div>
            <div className="flex items-center justify-between text-on-surface-variant mb-2">
              <span className="text-[11px] font-semibold uppercase tracking-wider">
                Active Peer Net
              </span>
              <span className="p-1.5 rounded-lg bg-surface-container-highest text-tertiary">
                <ArrowLeftRight className="w-4 h-4" />
              </span>
            </div>
            <div
              className={`text-3xl font-bold tracking-tight tabular-nums mb-1 ${
                peerNetPaise >= 0 ? 'text-primary' : 'text-error'
              }`}
            >
              {formatPaiseToINR(peerNetPaise, { showPlus: true })}
            </div>
            <div className="flex items-center justify-between text-xs">
              <span className="text-primary font-medium tabular-nums">
                +{formatPaiseToINR(summary?.totalLentOutstandingPaise ?? 0)} lent
              </span>
              <span className="text-error font-medium tabular-nums">
                -{formatPaiseToINR(summary?.totalBorrowedOutstandingPaise ?? 0)} owed
              </span>
            </div>
          </div>
          <div className="mt-3 pt-1 flex items-center gap-1.5 text-xs text-on-surface-variant">
            <Users className="w-4 h-4 text-tertiary" />
            <span>{summary?.activeLoansCount ?? 0} Active Peer Ledgers</span>
          </div>
        </div>
      </div>

      {/* Main Asymmetric Grid */}
      <div className="relative z-10 grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        {/* Left 8 Columns */}
        <div className="lg:col-span-8 flex flex-col gap-6">
          {/* Category Breakdown & Cashflow Dynamics */}
          <div className="bg-surface-container-low border border-white/5 p-6 rounded-xl shadow-md flex flex-col gap-5">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <div>
                <span className="text-[11px] font-semibold uppercase tracking-wider text-primary">
                  Monthly Analytics
                </span>
                <h2 className="text-xl font-semibold text-on-surface">
                  Cashflow &amp; Category Dynamics
                </h2>
              </div>

              <div className="inline-flex p-1 bg-surface-container-lowest rounded-lg border border-white/5">
                <button
                  type="button"
                  onClick={() => setChartTab('breakdown')}
                  className={`px-3 py-1.5 rounded text-xs font-semibold transition-colors ${
                    chartTab === 'breakdown'
                      ? 'bg-surface-container-high text-primary'
                      : 'text-on-surface-variant hover:text-on-surface'
                  }`}
                >
                  Category Breakdown
                </button>
                <button
                  type="button"
                  onClick={() => setChartTab('ratio')}
                  className={`px-3 py-1.5 rounded text-xs font-semibold transition-colors ${
                    chartTab === 'ratio'
                      ? 'bg-surface-container-high text-primary'
                      : 'text-on-surface-variant hover:text-on-surface'
                  }`}
                >
                  Inflow vs Outflow
                </button>
              </div>
            </div>

            {chartTab === 'breakdown' ? (
              breakdown.length === 0 ? (
                <div className="rounded-xl bg-surface-container-lowest/70 border border-white/5 p-8 text-center">
                  <p className="text-sm text-on-surface-variant mb-3">
                    No transactions recorded for <span className="text-on-surface font-medium">{month}</span> yet.
                  </p>
                  <Link
                    to="/transactions"
                    className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-primary text-on-primary text-xs font-semibold hover:bg-primary-fixed"
                  >
                    <PlusCircle className="w-4 h-4" />
                    Record First Transaction
                  </Link>
                </div>
              ) : (
                <div className="space-y-3.5">
                  {breakdown.map((item) => {
                    const widthPct = Math.max(
                      6,
                      Math.round(((item.totalAmountPaise || 0) / maxCategoryTotal) * 100),
                    );
                    const barColor =
                      item.type === 'INCOME'
                        ? 'bg-primary'
                        : item.type === 'EXPENSE'
                          ? 'bg-secondary'
                          : 'bg-tertiary';
                    return (
                      <div key={`${item.categoryName}-${item.type}`} className="space-y-1.5">
                        <div className="flex items-center justify-between text-xs">
                          <div className="flex items-center gap-2">
                            <span className="font-semibold text-on-surface">
                              {item.categoryName}
                            </span>
                            <span className="px-2 py-0.5 rounded bg-surface-container-highest text-[10px] font-semibold text-on-surface-variant">
                              {item.type} · {item.transactionCount} txn
                            </span>
                          </div>
                          <span className="font-semibold text-on-surface tabular-nums">
                            {formatPaiseToINR(item.totalAmountPaise)}
                          </span>
                        </div>
                        <div className="w-full h-2.5 rounded-full bg-surface-container-highest overflow-hidden">
                          <div
                            className={`h-full rounded-full ${barColor} transition-all duration-500`}
                            style={{ width: `${widthPct}%` }}
                          />
                        </div>
                      </div>
                    );
                  })}
                </div>
              )
            ) : (
              <div className="space-y-4">
                <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                  <div className="p-4 rounded-xl bg-surface-container-lowest/70 border border-white/5">
                    <span className="text-[11px] uppercase tracking-wider text-on-surface-variant">
                      Monthly Income
                    </span>
                    <div className="text-lg font-bold text-primary tabular-nums mt-1">
                      {formatPaiseToINR(incomePaise)}
                    </div>
                  </div>
                  <div className="p-4 rounded-xl bg-surface-container-lowest/70 border border-white/5">
                    <span className="text-[11px] uppercase tracking-wider text-on-surface-variant">
                      Monthly Expense
                    </span>
                    <div className="text-lg font-bold text-secondary tabular-nums mt-1">
                      {formatPaiseToINR(expensePaise)}
                    </div>
                  </div>
                  <div className="p-4 rounded-xl bg-surface-container-lowest/70 border border-white/5">
                    <span className="text-[11px] uppercase tracking-wider text-on-surface-variant">
                      Net Surplus
                    </span>
                    <div
                      className={`text-lg font-bold tabular-nums mt-1 ${
                        incomePaise - expensePaise >= 0 ? 'text-tertiary' : 'text-error'
                      }`}
                    >
                      {formatPaiseToINR(incomePaise - expensePaise, { showPlus: true })}
                    </div>
                  </div>
                </div>
                <svg className="w-full h-44 text-surface-container-highest" fill="none" viewBox="0 0 600 160">
                  <line stroke="currentColor" strokeDasharray="3 3" opacity="0.35" x1="0" x2="600" y1="35" y2="35" />
                  <line stroke="currentColor" strokeDasharray="3 3" opacity="0.35" x1="0" x2="600" y1="85" y2="85" />
                  <line stroke="currentColor" opacity="0.6" x1="0" x2="600" y1="135" y2="135" />
                  <rect
                    x="130"
                    y={135 - Math.max(12, Math.round((incomePaise / Math.max(incomePaise, expensePaise, 1)) * 105))}
                    width="90"
                    height={Math.max(12, Math.round((incomePaise / Math.max(incomePaise, expensePaise, 1)) * 105))}
                    rx="8"
                    fill="#4edea3"
                    fillOpacity="0.85"
                  />
                  <rect
                    x="360"
                    y={135 - Math.max(12, Math.round((expensePaise / Math.max(incomePaise, expensePaise, 1)) * 105))}
                    width="90"
                    height={Math.max(12, Math.round((expensePaise / Math.max(incomePaise, expensePaise, 1)) * 105))}
                    rx="8"
                    fill="#c0c1ff"
                    fillOpacity="0.85"
                  />
                </svg>
              </div>
            )}
          </div>

          {/* Recent Transactions */}
          <div className="bg-surface-container-low border border-white/5 p-6 rounded-xl shadow-md">
            <div className="flex items-center justify-between mb-4">
              <div>
                <h2 className="text-lg font-semibold text-on-surface">Recent Transactions</h2>
                <p className="text-xs text-on-surface-variant">
                  Latest entries from `/api/v1/transactions`
                </p>
              </div>
              <Link
                to="/transactions"
                className="text-primary hover:text-primary-fixed text-xs font-semibold inline-flex items-center gap-1"
              >
                <span>Open Ledger</span>
                <ChevronRight className="w-4 h-4" />
              </Link>
            </div>

            {recentTransactions.length === 0 ? (
              <div className="rounded-lg bg-surface-container-lowest/70 p-6 text-center text-sm text-on-surface-variant">
                No transactions yet. Create an account and record your first income or expense.
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm border-collapse">
                  <thead>
                    <tr className="text-on-surface-variant text-[11px] uppercase tracking-wider bg-surface-container-lowest/60">
                      <th className="py-2.5 px-3 font-semibold rounded-l-lg">Category &amp; Note</th>
                      <th className="py-2.5 px-3 font-semibold">Account</th>
                      <th className="py-2.5 px-3 font-semibold">Type</th>
                      <th className="py-2.5 px-3 font-semibold text-right rounded-r-lg">Amount</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-white/5">
                    {recentTransactions.map((tx) => {
                      const isIncome = tx.type === 'INCOME';
                      return (
                        <tr key={tx.id} className="hover:bg-surface-container-high/40 transition-colors">
                          <td className="py-3 px-3">
                            <div className="font-semibold text-on-surface">{tx.categoryName}</div>
                            <div className="text-xs text-on-surface-variant">
                              {tx.description || formatUtcDate(tx.occurredAt)}
                            </div>
                          </td>
                          <td className="py-3 px-3 text-on-surface-variant">{tx.accountName}</td>
                          <td className="py-3 px-3">
                            <span
                              className={`px-2 py-0.5 rounded text-[11px] font-semibold ${
                                isIncome
                                  ? 'bg-primary-container/20 text-primary'
                                  : tx.type === 'EXPENSE'
                                    ? 'bg-error-container/30 text-error'
                                    : 'bg-tertiary-container/20 text-tertiary'
                              }`}
                            >
                              {tx.type}
                            </span>
                          </td>
                          <td
                            className={`py-3 px-3 text-right font-semibold tabular-nums ${
                              isIncome ? 'text-primary' : 'text-on-surface'
                            }`}
                          >
                            {isIncome ? '+' : '-'}
                            {formatPaiseToINR(tx.amountPaise)}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </div>

        {/* Right 4 Columns */}
        <div className="lg:col-span-4 flex flex-col gap-6">
          {/* Accounts Widget */}
          <div className="bg-surface-container-low border border-white/5 p-6 rounded-xl shadow-md flex flex-col gap-4">
            <div className="flex items-center justify-between">
              <div>
                <h3 className="text-base font-semibold text-on-surface">Accounts</h3>
                <span className="text-xs text-on-surface-variant">Bank, UPI &amp; Cash pools</span>
              </div>
              <button
                type="button"
                onClick={() => setAccountModalOpen(true)}
                className="text-xs font-semibold text-primary hover:underline"
              >
                + New
              </button>
            </div>

            {(summary?.accounts || []).length === 0 ? (
              <div className="p-4 rounded-xl bg-surface-container-lowest/70 text-xs text-on-surface-variant">
                No accounts found. Add a Bank or UPI account to track transactions.
              </div>
            ) : (
              <div className="flex flex-col gap-2.5">
                {summary.accounts.map((acc) => (
                  <div
                    key={acc.id}
                    className="flex items-center justify-between p-3.5 rounded-xl bg-surface-container-lowest/80 border border-white/5"
                  >
                    <div className="flex items-center gap-3">
                      <div className="w-9 h-9 rounded-lg bg-surface-container-high flex items-center justify-center text-primary">
                        <Landmark className="w-4 h-4" />
                      </div>
                      <div>
                        <div className="text-sm font-semibold text-on-surface">{acc.name}</div>
                        <div className="text-[11px] uppercase tracking-wider text-on-surface-variant">
                          {acc.accountType}
                        </div>
                      </div>
                    </div>
                    <span className="text-sm font-bold text-on-surface tabular-nums">
                      {formatPaiseToINR(acc.balancePaise)}
                    </span>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Active Goals Widget */}
          <div className="bg-surface-container-low border border-white/5 p-6 rounded-xl shadow-md flex flex-col gap-4">
            <div className="flex items-center justify-between">
              <div>
                <h3 className="text-base font-semibold text-on-surface">Financial Goals</h3>
                <span className="text-xs text-on-surface-variant">
                  {summary?.activeGoalsCount ?? 0} active targets
                </span>
              </div>
              <Link to="/goals" className="text-xs font-semibold text-primary hover:underline">
                View All
              </Link>
            </div>

            {goals.length === 0 ? (
              <div className="p-4 rounded-xl bg-surface-container-lowest/70 text-xs text-on-surface-variant">
                No goals created yet. Set an emergency reserve or purchase target.
              </div>
            ) : (
              <div className="flex flex-col gap-3">
                {goals.map((goal) => {
                  const pct = Math.min(100, Math.round(goal.progressPercent || 0));
                  return (
                    <div
                      key={goal.id}
                      className="flex items-center justify-between p-3.5 rounded-xl bg-surface-container-lowest/80 border border-white/5"
                    >
                      <div className="flex items-center gap-3">
                        <div className="relative w-11 h-11 flex items-center justify-center shrink-0">
                          <svg className="w-11 h-11 -rotate-90" viewBox="0 0 36 36">
                            <path
                              className="text-surface-container-highest"
                              d="M18 2.0845 a 15.9155 15.9155 0 0 1 0 31.831 a 15.9155 15.9155 0 0 1 0 -31.831"
                              fill="none"
                              stroke="currentColor"
                              strokeWidth="3"
                            />
                            <path
                              className="text-primary"
                              d="M18 2.0845 a 15.9155 15.9155 0 0 1 0 31.831 a 15.9155 15.9155 0 0 1 0 -31.831"
                              fill="none"
                              stroke="currentColor"
                              strokeDasharray={`${pct}, 100`}
                              strokeLinecap="round"
                              strokeWidth="3"
                            />
                          </svg>
                          <span className="absolute text-[10px] font-bold text-on-surface tabular-nums">
                            {pct}%
                          </span>
                        </div>
                        <div className="min-w-0">
                          <div className="text-sm font-semibold text-on-surface truncate">
                            {goal.title}
                          </div>
                          <div className="text-xs text-on-surface-variant tabular-nums">
                            {formatPaiseToINR(goal.savedAmountPaise)} /{' '}
                            {formatPaiseToINR(goal.targetAmountPaise)}
                          </div>
                        </div>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>

          {/* Active Peer Debts Widget */}
          <div className="bg-surface-container-low border border-white/5 p-6 rounded-xl shadow-md flex flex-col gap-4">
            <div className="flex items-center justify-between">
              <div>
                <h3 className="text-base font-semibold text-on-surface">Peer Debt Reminders</h3>
                <span className="text-xs text-on-surface-variant">Active borrow &amp; lend</span>
              </div>
              <Link to="/loans" className="text-xs font-semibold text-primary hover:underline">
                Manage
              </Link>
            </div>

            {loans.length === 0 ? (
              <div className="p-4 rounded-xl bg-surface-container-lowest/70 text-xs text-on-surface-variant">
                Zero outstanding peer obligations.
              </div>
            ) : (
              <div className="flex flex-col gap-2.5">
                {loans.map((loan) => {
                  const isLent = loan.direction === 'LENT';
                  return (
                    <div
                      key={loan.id}
                      className="p-3.5 rounded-xl bg-surface-container-lowest/80 border border-white/5 flex items-center justify-between gap-2"
                    >
                      <div className="min-w-0">
                        <div className="text-sm font-semibold text-on-surface truncate">
                          {loan.counterpartyName}
                        </div>
                        <div className="text-xs text-on-surface-variant">
                          {isLent ? 'Owes you' : 'You owe'} · Due {loan.dueDate || 'Flexible'}
                        </div>
                      </div>
                      <span
                        className={`text-sm font-bold tabular-nums shrink-0 ${
                          isLent ? 'text-primary' : 'text-error'
                        }`}
                      >
                        {isLent ? '+' : '-'}
                        {formatPaiseToINR(loan.remainingAmountPaise)}
                      </span>
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        </div>
      </div>

      {/* Create Account Modal */}
      <Modal
        open={accountModalOpen}
        onClose={() => setAccountModalOpen(false)}
        title="Add Financial Account"
        subtitle="Balances are stored strictly in integer paise on the server."
      >
        <form onSubmit={handleCreateAccount} className="space-y-4">
          <div>
            <label htmlFor="acc-name" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
              Account Name
            </label>
            <input
              id="acc-name"
              type="text"
              required
              maxLength={100}
              value={accountForm.name}
              onChange={(e) => setAccountForm((prev) => ({ ...prev, name: e.target.value }))}
              placeholder="HDFC Primary UPI"
              className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface outline-none focus:border-primary"
            />
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label htmlFor="acc-type" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
                Type
              </label>
              <select
                id="acc-type"
                value={accountForm.accountType}
                onChange={(e) =>
                  setAccountForm((prev) => ({ ...prev, accountType: e.target.value }))
                }
                className="w-full h-10 px-3 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface outline-none focus:border-primary"
              >
                <option value="BANK">BANK</option>
                <option value="UPI">UPI</option>
                <option value="CASH">CASH</option>
              </select>
            </div>
            <div>
              <label htmlFor="acc-bal" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
                Initial Balance (₹)
              </label>
              <input
                id="acc-bal"
                type="number"
                min="0"
                step="0.01"
                value={accountForm.initialBalanceRupees}
                onChange={(e) =>
                  setAccountForm((prev) => ({ ...prev, initialBalanceRupees: e.target.value }))
                }
                className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface tabular-nums outline-none focus:border-primary"
              />
            </div>
          </div>

          <div className="flex items-center justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={() => setAccountModalOpen(false)}
              className="px-4 py-2 rounded-lg bg-surface-container-high text-on-surface-variant hover:text-on-surface text-sm font-medium"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={savingAccount || rupeesToPaise(accountForm.initialBalanceRupees) < 0}
              className="px-4 py-2 rounded-lg bg-primary text-on-primary text-sm font-semibold hover:bg-primary-fixed disabled:opacity-60"
            >
              {savingAccount ? 'Creating...' : 'Create Account'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
}

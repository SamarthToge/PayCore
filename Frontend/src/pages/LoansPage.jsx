import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  ArrowDownLeft,
  ArrowUpRight,
  CheckCheck,
  Filter,
  Plus,
  Trash2,
  Users,
  Wallet,
} from 'lucide-react';
import { Modal } from '../components/Modal';
import { StatusBanner } from '../components/StatusBanner';
import { financeApi } from '../services/api';
import { formatPaiseToINR, formatUtcDate, rupeesToPaise } from '../utils/currency';

export function LoansPage() {
  const [loans, setLoans] = useState([]);
  const [nameFilter, setNameFilter] = useState('');
  const [viewFilter, setViewFilter] = useState('ALL');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [success, setSuccess] = useState(null);

  const [createOpen, setCreateOpen] = useState(false);
  const [createForm, setCreateForm] = useState({
    counterpartyName: '',
    direction: 'LENT',
    category: 'Friends',
    amountRupees: '',
    dueDate: '',
    remark: '',
  });
  const [saving, setSaving] = useState(false);

  const [settleLoan, setSettleLoan] = useState(null);
  const [paymentRupees, setPaymentRupees] = useState('');

  const loadLoans = useCallback(async (query) => {
    try {
      const list = await financeApi.listLoans(query.trim() || undefined);
      setLoans(list || []);
      setError(null);
    } catch (err) {
      setError(err.message || 'Unable to load peer loans.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const list = await financeApi.listLoans(nameFilter.trim() || undefined);
        if (!active) return;
        setLoans(list || []);
        setError(null);
      } catch (err) {
        if (!active) return;
        setError(err.message || 'Unable to load peer loans.');
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, [nameFilter]);

  const metrics = useMemo(() => {
    let receivable = 0;
    let payable = 0;
    let activeCount = 0;
    for (const loan of loans) {
      if (loan.status === 'ACTIVE') {
        activeCount += 1;
        if (loan.direction === 'LENT') receivable += loan.remainingAmountPaise;
        if (loan.direction === 'BORROWED') payable += loan.remainingAmountPaise;
      }
    }
    return {
      receivable,
      payable,
      net: receivable - payable,
      activeCount,
    };
  }, [loans]);

  const filteredLoans = useMemo(() => {
    return loans.filter((loan) => {
      if (viewFilter === 'RECEIVABLE') return loan.direction === 'LENT' && loan.status === 'ACTIVE';
      if (viewFilter === 'PAYABLE') return loan.direction === 'BORROWED' && loan.status === 'ACTIVE';
      if (viewFilter === 'SETTLED') return loan.status === 'SETTLED';
      return true;
    });
  }, [loans, viewFilter]);

  const receivableLoans = filteredLoans.filter((l) => l.direction === 'LENT');
  const payableLoans = filteredLoans.filter((l) => l.direction === 'BORROWED');

  const handleCreateLoan = async (e) => {
    e.preventDefault();
    const amountPaise = rupeesToPaise(createForm.amountRupees);
    if (amountPaise <= 0) {
      setError('Loan amount must be greater than ₹0.');
      return;
    }

    setSaving(true);
    setError(null);
    try {
      await financeApi.createLoan({
        counterpartyName: createForm.counterpartyName.trim(),
        direction: createForm.direction,
        category: createForm.category.trim(),
        amountPaise,
        dueDate: createForm.dueDate || null,
        remark: createForm.remark.trim() || null,
      });
      setCreateOpen(false);
      setCreateForm({
        counterpartyName: '',
        direction: 'LENT',
        category: 'Friends',
        amountRupees: '',
        dueDate: '',
        remark: '',
      });
      setSuccess('Peer loan record created.');
      setLoading(true);
      await loadLoans(nameFilter);
    } catch (err) {
      setError(err.message || 'Unable to create loan record.');
    } finally {
      setSaving(false);
    }
  };

  const handleRecordPayment = async (e) => {
    e.preventDefault();
    if (!settleLoan) return;
    const paymentPaise = rupeesToPaise(paymentRupees);
    if (paymentPaise <= 0) {
      setError('Payment amount must be greater than ₹0.');
      return;
    }

    setSaving(true);
    setError(null);
    try {
      await financeApi.updateLoan(settleLoan.id, { paymentPaise });
      setSettleLoan(null);
      setPaymentRupees('');
      setSuccess('Repayment recorded on ledger.');
      setLoading(true);
      await loadLoans(nameFilter);
    } catch (err) {
      setError(err.message || 'Failed to record loan repayment.');
    } finally {
      setSaving(false);
    }
  };

  const handleDeleteLoan = async (id) => {
    try {
      await financeApi.deleteLoan(id);
      setSuccess('Loan record deleted.');
      setLoading(true);
      await loadLoans(nameFilter);
    } catch (err) {
      setError(err.message || 'Failed to delete loan.');
    }
  };

  const renderLoanCard = (loan) => {
    const isLent = loan.direction === 'LENT';
    const isSettled = loan.status === 'SETTLED';
    const settledPct =
      loan.amountPaise > 0
        ? Math.min(100, Math.round((loan.settledAmountPaise / loan.amountPaise) * 100))
        : 0;

    return (
      <div
        key={loan.id}
        className="rounded-xl bg-surface-container border border-white/5 hover:bg-surface-container-high/80 transition-all p-5 flex flex-col gap-3 shadow-md"
      >
        <div className="flex items-start justify-between gap-3">
          <div className="flex items-center gap-3">
            <div
              className={`w-11 h-11 rounded-full flex items-center justify-center font-semibold text-sm ${
                isLent ? 'bg-primary/15 text-primary' : 'bg-error-container/40 text-error'
              }`}
            >
              {loan.counterpartyName?.slice(0, 2).toUpperCase() || 'PR'}
            </div>
            <div>
              <div className="flex items-center gap-2">
                <span className="font-semibold text-on-surface">{loan.counterpartyName}</span>
                <span className="px-2 py-0.5 rounded bg-surface-container-highest text-[10px] font-semibold text-on-surface-variant">
                  {loan.category}
                </span>
              </div>
              <span className="text-xs text-on-surface-variant">
                Logged {formatUtcDate(loan.createdAt)} · {loan.status}
              </span>
            </div>
          </div>

          <div className="text-right">
            <div
              className={`text-lg font-bold tabular-nums ${
                isSettled ? 'text-on-surface-variant' : isLent ? 'text-primary' : 'text-error'
              }`}
            >
              {isLent ? '+' : '-'}
              {formatPaiseToINR(isSettled ? loan.amountPaise : loan.remainingAmountPaise)}
            </div>
            <div className="text-xs text-on-surface-variant tabular-nums">
              Orig. {formatPaiseToINR(loan.amountPaise)}
            </div>
          </div>
        </div>

        <div className="p-3 rounded-lg bg-surface-container-lowest/80 flex items-center justify-between gap-2 text-xs">
          <span className="text-on-surface truncate">
            {loan.remark || (isLent ? 'Receivable peer loan' : 'Payable peer debt')}
          </span>
          <span className="px-2 py-0.5 rounded-full bg-surface-container-highest text-on-surface-variant whitespace-nowrap">
            Due {loan.dueDate || 'Flexible'}
          </span>
        </div>

        <div className="space-y-1">
          <div className="w-full h-1.5 rounded-full bg-surface-container-highest overflow-hidden">
            <div
              className={`h-full rounded-full ${isLent ? 'bg-primary' : 'bg-secondary'}`}
              style={{ width: `${settledPct}%` }}
            />
          </div>
          <div className="flex justify-between text-[11px] text-on-surface-variant tabular-nums">
            <span>Settled: {formatPaiseToINR(loan.settledAmountPaise)}</span>
            <span>{settledPct}% repaid</span>
          </div>
        </div>

        <div className="flex items-center justify-end gap-2 pt-1">
          {!isSettled && (
            <button
              type="button"
              onClick={() => {
                setSettleLoan(loan);
                setPaymentRupees((loan.remainingAmountPaise / 100).toFixed(2));
              }}
              className="px-3 py-1.5 rounded-lg bg-primary-container/20 text-primary hover:bg-primary hover:text-on-primary text-xs font-semibold inline-flex items-center gap-1 transition-colors"
            >
              <CheckCheck className="w-3.5 h-3.5" />
              <span>Record Payment</span>
            </button>
          )}
          <button
            type="button"
            onClick={() => handleDeleteLoan(loan.id)}
            className="p-1.5 rounded-lg bg-error-container/25 text-error hover:bg-error-container/50 transition-colors"
            title="Delete loan"
          >
            <Trash2 className="w-4 h-4" />
          </button>
        </div>
      </div>
    );
  };

  return (
    <div className="flex flex-col gap-6 pb-8">
      {/* Header & Controls */}
      <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-4">
        <div>
          <div className="flex items-center gap-2 text-primary text-[11px] font-semibold uppercase tracking-widest mb-1">
            <span className="w-1.5 h-1.5 rounded-full bg-primary animate-pulse" />
            <span>Peer-to-Peer Settlement Ledger</span>
          </div>
          <h1 className="text-2xl sm:text-3xl font-semibold text-on-surface tracking-tight">
            Borrow &amp; Lend Ledger
          </h1>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <div className="relative min-w-[220px]">
            <Filter className="w-4 h-4 text-outline absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={nameFilter}
              onChange={(e) => {
                setLoading(true);
                setNameFilter(e.target.value);
              }}
              placeholder="Filter by person..."
              className="w-full h-10 pl-9 pr-3 rounded-lg bg-surface-container border border-white/10 text-sm text-on-surface placeholder:text-outline outline-none focus:border-primary"
            />
          </div>

          <div className="inline-flex bg-surface-container-lowest p-1 rounded-lg border border-white/5">
            {[
              { id: 'ALL', label: 'All' },
              { id: 'RECEIVABLE', label: 'I am Owed' },
              { id: 'PAYABLE', label: 'I Owe' },
              { id: 'SETTLED', label: 'Settled' },
            ].map((tab) => (
              <button
                key={tab.id}
                type="button"
                onClick={() => setViewFilter(tab.id)}
                className={`px-3 py-1.5 rounded text-xs font-semibold transition-colors ${
                  viewFilter === tab.id
                    ? 'bg-primary text-on-primary'
                    : 'text-on-surface-variant hover:text-on-surface'
                }`}
              >
                {tab.label}
              </button>
            ))}
          </div>

          <button
            type="button"
            onClick={() => setCreateOpen(true)}
            className="h-10 px-4 rounded-lg bg-primary text-on-primary text-sm font-semibold hover:bg-primary-fixed hover:text-on-primary-fixed inline-flex items-center gap-1.5 transition-colors shadow-[0_0_16px_-2px_rgba(78,222,163,0.35)]"
          >
            <Plus className="w-4 h-4" />
            <span>Add Loan / Debt</span>
          </button>
        </div>
      </div>

      <StatusBanner
        error={error}
        success={success}
        onDismiss={() => {
          setError(null);
          setSuccess(null);
        }}
      />

      {/* 4 Summary Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        <div className="rounded-xl bg-surface-container border border-white/5 p-5">
          <div className="flex items-center justify-between text-on-surface-variant text-xs mb-2">
            <span>Total You Are Owed</span>
            <ArrowDownLeft className="w-4 h-4 text-primary" />
          </div>
          <div className="text-2xl font-bold text-primary tabular-nums">
            +{formatPaiseToINR(metrics.receivable)}
          </div>
        </div>

        <div className="rounded-xl bg-surface-container border border-white/5 p-5">
          <div className="flex items-center justify-between text-on-surface-variant text-xs mb-2">
            <span>Total You Owe</span>
            <ArrowUpRight className="w-4 h-4 text-error" />
          </div>
          <div className="text-2xl font-bold text-error tabular-nums">
            -{formatPaiseToINR(metrics.payable)}
          </div>
        </div>

        <div className="rounded-xl bg-surface-container border border-white/5 p-5">
          <div className="flex items-center justify-between text-on-surface-variant text-xs mb-2">
            <span>Net Peer Position</span>
            <Wallet className="w-4 h-4 text-tertiary" />
          </div>
          <div
            className={`text-2xl font-bold tabular-nums ${
              metrics.net >= 0 ? 'text-on-surface' : 'text-error'
            }`}
          >
            {formatPaiseToINR(metrics.net, { showPlus: true })}
          </div>
        </div>

        <div className="rounded-xl bg-surface-container-high border border-white/5 p-5">
          <div className="flex items-center justify-between text-on-surface-variant text-xs mb-2">
            <span>Active Ledgers</span>
            <Users className="w-4 h-4 text-tertiary" />
          </div>
          <div className="text-2xl font-bold text-on-surface tabular-nums">
            {metrics.activeCount}
          </div>
        </div>
      </div>

      {/* 2-Column Split */}
      {loading ? (
        <div className="p-10 text-center text-sm text-on-surface-variant">Loading loans...</div>
      ) : (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          <div className="flex flex-col gap-4">
            <div className="flex items-center justify-between px-1">
              <div className="flex items-center gap-2">
                <span className="w-2.5 h-2.5 rounded-full bg-primary shadow-[0_0_8px_rgba(78,222,163,0.6)]" />
                <h2 className="text-lg font-semibold text-on-surface">
                  People Who Owe You (Receivable)
                </h2>
              </div>
              <span className="px-2 py-0.5 rounded bg-primary/10 text-primary text-xs font-semibold">
                {receivableLoans.length}
              </span>
            </div>
            {receivableLoans.length === 0 ? (
              <div className="rounded-xl bg-surface-container-low border border-white/5 p-6 text-sm text-on-surface-variant">
                No receivable loans in this filter.
              </div>
            ) : (
              receivableLoans.map(renderLoanCard)
            )}
          </div>

          <div className="flex flex-col gap-4">
            <div className="flex items-center justify-between px-1">
              <div className="flex items-center gap-2">
                <span className="w-2.5 h-2.5 rounded-full bg-error shadow-[0_0_8px_rgba(255,180,171,0.6)]" />
                <h2 className="text-lg font-semibold text-on-surface">
                  People You Owe (Payable)
                </h2>
              </div>
              <span className="px-2 py-0.5 rounded bg-error-container/30 text-error text-xs font-semibold">
                {payableLoans.length}
              </span>
            </div>
            {payableLoans.length === 0 ? (
              <div className="rounded-xl bg-surface-container-low border border-white/5 p-6 text-sm text-on-surface-variant">
                No payable obligations in this filter.
              </div>
            ) : (
              payableLoans.map(renderLoanCard)
            )}
          </div>
        </div>
      )}

      {/* Create Loan Modal */}
      <Modal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        title="Add Peer Loan / Debt"
        subtitle="Record money lent to a friend or borrowed from someone."
      >
        <form onSubmit={handleCreateLoan} className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label htmlFor="loan-person" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
                Counterparty Name
              </label>
              <input
                id="loan-person"
                type="text"
                required
                maxLength={120}
                value={createForm.counterpartyName}
                onChange={(e) =>
                  setCreateForm((p) => ({ ...p, counterpartyName: e.target.value }))
                }
                placeholder="Aarav"
                className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface outline-none focus:border-primary"
              />
            </div>

            <div>
              <label htmlFor="loan-dir" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
                Direction
              </label>
              <select
                id="loan-dir"
                value={createForm.direction}
                onChange={(e) => setCreateForm((p) => ({ ...p, direction: e.target.value }))}
                className="w-full h-10 px-3 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface outline-none focus:border-primary"
              >
                <option value="LENT">LENT (They owe me)</option>
                <option value="BORROWED">BORROWED (I owe them)</option>
              </select>
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label htmlFor="loan-amt" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
                Principal Amount (₹)
              </label>
              <input
                id="loan-amt"
                type="number"
                required
                min="0.01"
                step="0.01"
                value={createForm.amountRupees}
                onChange={(e) => setCreateForm((p) => ({ ...p, amountRupees: e.target.value }))}
                placeholder="500.00"
                className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface tabular-nums outline-none focus:border-primary"
              />
            </div>

            <div>
              <label htmlFor="loan-due" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
                Due Date
              </label>
              <input
                id="loan-due"
                type="date"
                value={createForm.dueDate}
                onChange={(e) => setCreateForm((p) => ({ ...p, dueDate: e.target.value }))}
                className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface outline-none focus:border-primary"
              />
            </div>
          </div>

          <div>
            <label htmlFor="loan-cat" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
              Category
            </label>
            <input
              id="loan-cat"
              type="text"
              required
              maxLength={80}
              value={createForm.category}
              onChange={(e) => setCreateForm((p) => ({ ...p, category: e.target.value }))}
              className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface outline-none focus:border-primary"
            />
          </div>

          <div>
            <label htmlFor="loan-remark" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
              Remark
            </label>
            <input
              id="loan-remark"
              type="text"
              maxLength={255}
              value={createForm.remark}
              onChange={(e) => setCreateForm((p) => ({ ...p, remark: e.target.value }))}
              placeholder="Dinner split / Ticket advance"
              className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface outline-none focus:border-primary"
            />
          </div>

          <div className="flex items-center justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={() => setCreateOpen(false)}
              className="px-4 py-2 rounded-lg bg-surface-container-high text-on-surface-variant hover:text-on-surface text-sm font-medium"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={saving}
              className="px-4 py-2 rounded-lg bg-primary text-on-primary text-sm font-semibold hover:bg-primary-fixed disabled:opacity-60"
            >
              {saving ? 'Saving...' : 'Save Record'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Record Repayment Modal */}
      <Modal
        open={Boolean(settleLoan)}
        onClose={() => setSettleLoan(null)}
        title={`Record Payment — ${settleLoan?.counterpartyName || ''}`}
        subtitle={`Remaining balance: ${formatPaiseToINR(settleLoan?.remainingAmountPaise ?? 0)}`}
      >
        <form onSubmit={handleRecordPayment} className="space-y-4">
          <div>
            <label htmlFor="loan-pay" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
              Payment Amount (₹)
            </label>
            <input
              id="loan-pay"
              type="number"
              required
              min="0.01"
              step="0.01"
              value={paymentRupees}
              onChange={(e) => setPaymentRupees(e.target.value)}
              className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface tabular-nums outline-none focus:border-primary"
            />
          </div>
          <div className="flex items-center justify-end gap-2">
            <button
              type="button"
              onClick={() => setSettleLoan(null)}
              className="px-4 py-2 rounded-lg bg-surface-container-high text-on-surface-variant hover:text-on-surface text-sm font-medium"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={saving}
              className="px-4 py-2 rounded-lg bg-primary text-on-primary text-sm font-semibold hover:bg-primary-fixed disabled:opacity-60"
            >
              {saving ? 'Settling...' : 'Confirm Payment'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
}

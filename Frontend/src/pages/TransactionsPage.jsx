import { useCallback, useEffect, useMemo, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  ArrowDownLeft,
  ArrowLeftRight,
  ArrowUpRight,
  Edit3,
  Filter,
  Plus,
  Trash2,
} from 'lucide-react';
import { Modal } from '../components/Modal';
import { StatusBanner } from '../components/StatusBanner';
import { financeApi } from '../services/api';
import {
  formatPaiseToINR,
  formatUtcDateTime,
  paiseToRupeeInput,
  rupeesToPaise,
} from '../utils/currency';

export function TransactionsPage() {
  const [searchParams] = useSearchParams();
  const [transactions, setTransactions] = useState([]);
  const [accounts, setAccounts] = useState([]);
  const [typeFilter, setTypeFilter] = useState('ALL');
  const [categoryFilter, setCategoryFilter] = useState('');
  const [searchQuery, setSearchQuery] = useState(() => searchParams.get('q') || '');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [success, setSuccess] = useState(null);

  const [modalOpen, setModalOpen] = useState(false);
  const [editingTx, setEditingTx] = useState(null);
  const [submitting, setSubmitting] = useState(false);
  const [form, setForm] = useState({
    accountId: '',
    targetAccountId: '',
    type: 'EXPENSE',
    categoryName: '',
    amountRupees: '',
    description: '',
  });

  const loadData = useCallback(async (type, category) => {
    try {
      const [txList, accList] = await Promise.all([
        financeApi.listTransactions({
          type: type === 'ALL' ? undefined : type,
          category: category.trim() || undefined,
        }),
        financeApi.listAccounts(),
      ]);
      setTransactions(txList || []);
      setAccounts(accList || []);
      setError(null);
    } catch (err) {
      setError(err.message || 'Failed to load transactions.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const [txList, accList] = await Promise.all([
          financeApi.listTransactions({
            type: typeFilter === 'ALL' ? undefined : typeFilter,
            category: categoryFilter.trim() || undefined,
          }),
          financeApi.listAccounts(),
        ]);
        if (!active) return;
        setTransactions(txList || []);
        setAccounts(accList || []);
        setError(null);
      } catch (err) {
        if (!active) return;
        setError(err.message || 'Failed to load transactions.');
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, [typeFilter, categoryFilter]);

  const visibleTransactions = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    if (!q) return transactions;
    return transactions.filter(
      (tx) =>
        tx.categoryName?.toLowerCase().includes(q) ||
        tx.description?.toLowerCase().includes(q) ||
        tx.accountName?.toLowerCase().includes(q),
    );
  }, [transactions, searchQuery]);

  const stats = useMemo(() => {
    let inflow = 0;
    let outflow = 0;
    for (const tx of visibleTransactions) {
      if (tx.type === 'INCOME') inflow += tx.amountPaise;
      if (tx.type === 'EXPENSE') outflow += tx.amountPaise;
    }
    return { inflow, outflow, net: inflow - outflow };
  }, [visibleTransactions]);

  const openCreateModal = () => {
    setEditingTx(null);
    setForm({
      accountId: accounts[0]?.id || '',
      targetAccountId: accounts[1]?.id || '',
      type: 'EXPENSE',
      categoryName: '',
      amountRupees: '',
      description: '',
    });
    setModalOpen(true);
  };

  const openEditModal = (tx) => {
    setEditingTx(tx);
    setForm({
      accountId: tx.accountId,
      targetAccountId: '',
      type: tx.type,
      categoryName: tx.categoryName,
      amountRupees: paiseToRupeeInput(tx.amountPaise),
      description: tx.description || '',
    });
    setModalOpen(true);
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    const amountPaise = rupeesToPaise(form.amountRupees);
    if (amountPaise <= 0) {
      setError('Amount must be greater than ₹0.00.');
      return;
    }

    setSubmitting(true);
    setError(null);
    try {
      if (editingTx) {
        await financeApi.updateTransaction(editingTx.id, {
          type: form.type,
          categoryName: form.categoryName.trim(),
          amountPaise,
          description: form.description.trim() || null,
        });
        setSuccess('Transaction updated and account balance recalculated.');
      } else {
        await financeApi.createTransaction({
          accountId: form.accountId,
          targetAccountId:
            form.type === 'TRANSFER' && form.targetAccountId ? form.targetAccountId : null,
          type: form.type,
          categoryName: form.categoryName.trim(),
          amountPaise,
          description: form.description.trim() || null,
        });
        setSuccess('Transaction recorded in integer paise.');
      }
      setModalOpen(false);
      setLoading(true);
      await loadData(typeFilter, categoryFilter);
    } catch (err) {
      setError(err.message || 'Unable to save transaction.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleDelete = async (id) => {
    setError(null);
    setSuccess(null);
    try {
      await financeApi.deleteTransaction(id);
      setSuccess('Transaction deleted and account balance reversed.');
      setLoading(true);
      await loadData(typeFilter, categoryFilter);
    } catch (err) {
      setError(err.message || 'Failed to delete transaction.');
    }
  };

  return (
    <div className="flex flex-col gap-6 pb-8">
      <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-4">
        <div>
          <div className="flex items-center gap-2 text-primary text-[11px] font-semibold uppercase tracking-widest mb-1">
            <span className="w-2 h-2 rounded-full bg-primary animate-pulse" />
            <span>Phase 1 Cashflow Ledger</span>
          </div>
          <h1 className="text-2xl sm:text-3xl font-semibold text-on-surface tracking-tight">
            Transactions Ledger
          </h1>
          <p className="text-sm text-on-surface-variant mt-1">
            Track manual income, expenses, and internal account transfers with atomic balance consistency.
          </p>
        </div>

        <button
          type="button"
          onClick={openCreateModal}
          disabled={accounts.length === 0}
          className="h-10 px-4 rounded-lg bg-primary text-on-primary text-sm font-semibold hover:bg-primary-fixed hover:text-on-primary-fixed inline-flex items-center gap-2 transition-colors shadow-[0_0_16px_-2px_rgba(78,222,163,0.35)] disabled:opacity-50"
        >
          <Plus className="w-4 h-4" />
          <span>Add Transaction</span>
        </button>
      </div>

      <StatusBanner
        error={error}
        success={success}
        onDismiss={() => {
          setError(null);
          setSuccess(null);
        }}
      />

      {accounts.length === 0 && !loading && (
        <div className="p-4 rounded-xl bg-surface-container-low border border-secondary/30 text-sm text-on-surface-variant">
          Create at least one account from the <span className="text-primary font-semibold">Dashboard</span> before recording transactions.
        </div>
      )}

      {/* Summary Strip */}
      <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
        <div className="rounded-xl bg-surface-container-low border border-white/5 p-5 flex items-center justify-between">
          <div>
            <span className="text-[11px] uppercase tracking-wider text-on-surface-variant font-semibold">
              Filtered Inflow
            </span>
            <div className="text-2xl font-bold text-primary tabular-nums mt-1">
              +{formatPaiseToINR(stats.inflow)}
            </div>
          </div>
          <div className="w-10 h-10 rounded-lg bg-primary/15 flex items-center justify-center text-primary">
            <ArrowDownLeft className="w-5 h-5" />
          </div>
        </div>

        <div className="rounded-xl bg-surface-container-low border border-white/5 p-5 flex items-center justify-between">
          <div>
            <span className="text-[11px] uppercase tracking-wider text-on-surface-variant font-semibold">
              Filtered Outflow
            </span>
            <div className="text-2xl font-bold text-error tabular-nums mt-1">
              -{formatPaiseToINR(stats.outflow)}
            </div>
          </div>
          <div className="w-10 h-10 rounded-lg bg-error-container/30 flex items-center justify-center text-error">
            <ArrowUpRight className="w-5 h-5" />
          </div>
        </div>

        <div className="rounded-xl bg-surface-container-low border border-white/5 p-5 flex items-center justify-between">
          <div>
            <span className="text-[11px] uppercase tracking-wider text-on-surface-variant font-semibold">
              Net Flow ({visibleTransactions.length} entries)
            </span>
            <div
              className={`text-2xl font-bold tabular-nums mt-1 ${
                stats.net >= 0 ? 'text-tertiary' : 'text-error'
              }`}
            >
              {formatPaiseToINR(stats.net, { showPlus: true })}
            </div>
          </div>
          <div className="w-10 h-10 rounded-lg bg-tertiary/15 flex items-center justify-center text-tertiary">
            <ArrowLeftRight className="w-5 h-5" />
          </div>
        </div>
      </div>

      {/* Filters Bar */}
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-3 bg-surface-container-low border border-white/5 p-4 rounded-xl">
        <div className="flex flex-wrap items-center gap-2">
          {['ALL', 'INCOME', 'EXPENSE', 'TRANSFER'].map((item) => (
            <button
              key={item}
              type="button"
              onClick={() => {
                setLoading(true);
                setTypeFilter(item);
              }}
              className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-colors ${
                typeFilter === item
                  ? 'bg-primary text-on-primary'
                  : 'bg-surface-container-lowest text-on-surface-variant hover:text-on-surface'
              }`}
            >
              {item}
            </button>
          ))}
        </div>

        <div className="flex flex-col sm:flex-row gap-2.5">
          <div className="relative">
            <Filter className="w-4 h-4 text-outline absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={categoryFilter}
              onChange={(e) => {
                setLoading(true);
                setCategoryFilter(e.target.value);
              }}
              placeholder="Category exact match..."
              className="h-9 pl-9 pr-3 rounded-lg bg-surface-container-lowest border border-white/10 text-xs text-on-surface placeholder:text-outline outline-none focus:border-primary"
            />
          </div>
          <input
            type="text"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Quick search text..."
            className="h-9 px-3 rounded-lg bg-surface-container-lowest border border-white/10 text-xs text-on-surface placeholder:text-outline outline-none focus:border-primary"
          />
        </div>
      </div>

      {/* Transactions Table */}
      <div className="bg-surface-container-low border border-white/5 rounded-xl shadow-md overflow-hidden">
        {loading ? (
          <div className="p-10 text-center text-sm text-on-surface-variant">
            Loading transactions...
          </div>
        ) : visibleTransactions.length === 0 ? (
          <div className="p-10 text-center text-sm text-on-surface-variant">
            No transactions match the current filter.
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm border-collapse">
              <thead>
                <tr className="bg-surface-container-lowest/70 text-on-surface-variant text-[11px] uppercase tracking-wider border-b border-white/5">
                  <th className="py-3 px-4 font-semibold">Occurred</th>
                  <th className="py-3 px-4 font-semibold">Category &amp; Description</th>
                  <th className="py-3 px-4 font-semibold">Account</th>
                  <th className="py-3 px-4 font-semibold">Type</th>
                  <th className="py-3 px-4 font-semibold text-right">Amount</th>
                  <th className="py-3 px-4 font-semibold text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/5">
                {visibleTransactions.map((tx) => {
                  const isIncome = tx.type === 'INCOME';
                  return (
                    <tr key={tx.id} className="hover:bg-surface-container-high/40 transition-colors">
                      <td className="py-3.5 px-4 text-xs text-on-surface-variant whitespace-nowrap tabular-nums">
                        {formatUtcDateTime(tx.occurredAt)}
                      </td>
                      <td className="py-3.5 px-4">
                        <div className="font-semibold text-on-surface">{tx.categoryName}</div>
                        {tx.description && (
                          <div className="text-xs text-on-surface-variant">{tx.description}</div>
                        )}
                      </td>
                      <td className="py-3.5 px-4 text-on-surface-variant">{tx.accountName}</td>
                      <td className="py-3.5 px-4">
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
                        className={`py-3.5 px-4 text-right font-semibold tabular-nums whitespace-nowrap ${
                          isIncome ? 'text-primary' : 'text-on-surface'
                        }`}
                      >
                        {isIncome ? '+' : '-'}
                        {formatPaiseToINR(tx.amountPaise)}
                      </td>
                      <td className="py-3.5 px-4 text-right whitespace-nowrap">
                        <div className="inline-flex items-center gap-1.5">
                          <button
                            type="button"
                            onClick={() => openEditModal(tx)}
                            className="p-1.5 rounded-lg bg-surface-container-highest text-on-surface-variant hover:text-on-surface transition-colors"
                            title="Edit transaction"
                          >
                            <Edit3 className="w-3.5 h-3.5" />
                          </button>
                          <button
                            type="button"
                            onClick={() => handleDelete(tx.id)}
                            className="p-1.5 rounded-lg bg-error-container/25 text-error hover:bg-error-container/50 transition-colors"
                            title="Delete and reverse balance"
                          >
                            <Trash2 className="w-3.5 h-3.5" />
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {/* Create / Edit Transaction Modal */}
      <Modal
        open={modalOpen}
        onClose={() => setModalOpen(false)}
        title={editingTx ? 'Edit Transaction' : 'Record Transaction'}
        subtitle="Account balances update atomically on the server."
      >
        <form onSubmit={handleSubmit} className="space-y-4">
          {!editingTx && (
            <div>
              <label htmlFor="tx-account" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
                Account
              </label>
              <select
                id="tx-account"
                required
                value={form.accountId}
                onChange={(e) => setForm((prev) => ({ ...prev, accountId: e.target.value }))}
                className="w-full h-10 px-3 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface outline-none focus:border-primary"
              >
                {accounts.map((acc) => (
                  <option key={acc.id} value={acc.id}>
                    {acc.name} ({formatPaiseToINR(acc.balancePaise)})
                  </option>
                ))}
              </select>
            </div>
          )}

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label htmlFor="tx-type" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
                Type
              </label>
              <select
                id="tx-type"
                value={form.type}
                onChange={(e) => setForm((prev) => ({ ...prev, type: e.target.value }))}
                className="w-full h-10 px-3 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface outline-none focus:border-primary"
              >
                <option value="EXPENSE">EXPENSE</option>
                <option value="INCOME">INCOME</option>
                <option value="TRANSFER">TRANSFER</option>
              </select>
            </div>

            <div>
              <label htmlFor="tx-amount" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
                Amount (₹)
              </label>
              <input
                id="tx-amount"
                type="number"
                required
                min="0.01"
                step="0.01"
                value={form.amountRupees}
                onChange={(e) => setForm((prev) => ({ ...prev, amountRupees: e.target.value }))}
                placeholder="450.00"
                className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface tabular-nums outline-none focus:border-primary"
              />
            </div>
          </div>

          {!editingTx && form.type === 'TRANSFER' && accounts.length > 1 && (
            <div>
              <label htmlFor="tx-target" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
                Target Account (Optional)
              </label>
              <select
                id="tx-target"
                value={form.targetAccountId}
                onChange={(e) =>
                  setForm((prev) => ({ ...prev, targetAccountId: e.target.value }))
                }
                className="w-full h-10 px-3 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface outline-none focus:border-primary"
              >
                <option value="">External / Unlinked</option>
                {accounts
                  .filter((a) => a.id !== form.accountId)
                  .map((acc) => (
                    <option key={acc.id} value={acc.id}>
                      {acc.name} ({formatPaiseToINR(acc.balancePaise)})
                    </option>
                  ))}
              </select>
            </div>
          )}

          <div>
            <label htmlFor="tx-cat" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
              Category
            </label>
            <input
              id="tx-cat"
              type="text"
              required
              maxLength={80}
              value={form.categoryName}
              onChange={(e) => setForm((prev) => ({ ...prev, categoryName: e.target.value }))}
              placeholder="Groceries, Salary, Rent..."
              className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface outline-none focus:border-primary"
            />
          </div>

          <div>
            <label htmlFor="tx-desc" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
              Description
            </label>
            <input
              id="tx-desc"
              type="text"
              maxLength={255}
              value={form.description}
              onChange={(e) => setForm((prev) => ({ ...prev, description: e.target.value }))}
              placeholder="Optional note or merchant reference"
              className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface outline-none focus:border-primary"
            />
          </div>

          <div className="flex items-center justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={() => setModalOpen(false)}
              className="px-4 py-2 rounded-lg bg-surface-container-high text-on-surface-variant hover:text-on-surface text-sm font-medium"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="px-4 py-2 rounded-lg bg-primary text-on-primary text-sm font-semibold hover:bg-primary-fixed disabled:opacity-60"
            >
              {submitting ? 'Saving...' : editingTx ? 'Update Transaction' : 'Save Transaction'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
}

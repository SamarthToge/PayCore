import { useCallback, useEffect, useMemo, useState } from 'react';
import { CheckCircle2, Flag, Pause, Play, PlusCircle, Trash2 } from 'lucide-react';
import { Modal } from '../components/Modal';
import { StatusBanner } from '../components/StatusBanner';
import { financeApi } from '../services/api';
import { formatPaiseToINR, rupeesToPaise } from '../utils/currency';

export function GoalsPage() {
  const [goals, setGoals] = useState([]);
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [success, setSuccess] = useState(null);

  const [createOpen, setCreateOpen] = useState(false);
  const [createForm, setCreateForm] = useState({
    title: '',
    category: 'Savings',
    targetRupees: '',
    initialSavedRupees: '0',
    targetDate: '',
    remark: '',
  });
  const [saving, setSaving] = useState(false);

  const [fundGoal, setFundGoal] = useState(null);
  const [contributionRupees, setContributionRupees] = useState('');

  const loadGoals = useCallback(async (filter) => {
    try {
      const list = await financeApi.listGoals(filter === 'ALL' ? undefined : filter);
      setGoals(list || []);
      setError(null);
    } catch (err) {
      setError(err.message || 'Unable to load savings goals.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const list = await financeApi.listGoals(statusFilter === 'ALL' ? undefined : statusFilter);
        if (!active) return;
        setGoals(list || []);
        setError(null);
      } catch (err) {
        if (!active) return;
        setError(err.message || 'Unable to load savings goals.');
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, [statusFilter]);

  const totals = useMemo(() => {
    let target = 0;
    let saved = 0;
    let activeCount = 0;
    for (const g of goals) {
      if (g.status !== 'CANCELLED') {
        target += g.targetAmountPaise;
        saved += g.savedAmountPaise;
      }
      if (g.status === 'ACTIVE') activeCount += 1;
    }
    const pct = target > 0 ? Math.min(100, Math.round((saved / target) * 1000) / 10) : 0;
    return { target, saved, remaining: Math.max(0, target - saved), activeCount, pct };
  }, [goals]);

  const handleCreateGoal = async (e) => {
    e.preventDefault();
    const targetAmountPaise = rupeesToPaise(createForm.targetRupees);
    const initialSavedAmountPaise = Math.max(
      0,
      Math.round((Number.parseFloat(createForm.initialSavedRupees || '0') || 0) * 100),
    );
    if (targetAmountPaise <= 0) {
      setError('Target amount must be greater than ₹0.');
      return;
    }

    setSaving(true);
    setError(null);
    try {
      await financeApi.createGoal({
        title: createForm.title.trim(),
        category: createForm.category.trim(),
        targetAmountPaise,
        initialSavedAmountPaise,
        targetDate: createForm.targetDate || null,
        remark: createForm.remark.trim() || null,
      });
      setCreateOpen(false);
      setCreateForm({
        title: '',
        category: 'Savings',
        targetRupees: '',
        initialSavedRupees: '0',
        targetDate: '',
        remark: '',
      });
      setSuccess('Savings goal created.');
      setLoading(true);
      await loadGoals(statusFilter);
    } catch (err) {
      setError(err.message || 'Failed to create savings goal.');
    } finally {
      setSaving(false);
    }
  };

  const handleContribute = async (e) => {
    e.preventDefault();
    if (!fundGoal) return;
    const contributionPaise = rupeesToPaise(contributionRupees);
    if (contributionPaise <= 0) {
      setError('Contribution must be greater than ₹0.');
      return;
    }

    setSaving(true);
    setError(null);
    try {
      await financeApi.updateGoal(fundGoal.id, { contributionPaise });
      setFundGoal(null);
      setContributionRupees('');
      setSuccess('Contribution allocated to goal.');
      setLoading(true);
      await loadGoals(statusFilter);
    } catch (err) {
      setError(err.message || 'Failed to contribute to goal.');
    } finally {
      setSaving(false);
    }
  };

  const handleTogglePause = async (goal) => {
    const nextStatus = goal.status === 'PAUSED' ? 'ACTIVE' : 'PAUSED';
    try {
      await financeApi.updateGoal(goal.id, { status: nextStatus });
      setSuccess(`Goal "${goal.title}" marked ${nextStatus}.`);
      setLoading(true);
      await loadGoals(statusFilter);
    } catch (err) {
      setError(err.message || 'Unable to update goal status.');
    }
  };

  const handleDeleteGoal = async (id) => {
    try {
      await financeApi.deleteGoal(id);
      setSuccess('Goal removed.');
      setLoading(true);
      await loadGoals(statusFilter);
    } catch (err) {
      setError(err.message || 'Failed to delete goal.');
    }
  };

  const circumference = 263.89;
  const dashOffset = circumference - (circumference * Math.min(100, totals.pct)) / 100;

  return (
    <div className="flex flex-col gap-6 pb-8">
      {/* Header */}
      <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-4">
        <div>
          <div className="flex items-center gap-2 text-primary text-[11px] font-semibold uppercase tracking-widest mb-1">
            <span className="w-1.5 h-1.5 rounded-full bg-primary animate-pulse" />
            <span>Deterministic Wealth Engine</span>
          </div>
          <h1 className="text-2xl sm:text-3xl font-semibold text-on-surface tracking-tight">
            Financial Goals &amp; Milestones
          </h1>
          <p className="text-sm text-on-surface-variant mt-1">
            Track emergency reserves, target dates, and incremental savings contributions in integer paise.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <div className="inline-flex rounded-lg bg-surface-container-low p-1 border border-white/5">
            {['ALL', 'ACTIVE', 'COMPLETED', 'PAUSED'].map((status) => (
              <button
                key={status}
                type="button"
                onClick={() => {
                  setLoading(true);
                  setStatusFilter(status);
                }}
                className={`px-3 py-1.5 rounded-md text-xs font-semibold transition-colors ${
                  statusFilter === status
                    ? 'bg-surface-container-high text-primary'
                    : 'text-on-surface-variant hover:text-on-surface'
                }`}
              >
                {status}
              </button>
            ))}
          </div>

          <button
            type="button"
            onClick={() => setCreateOpen(true)}
            className="h-10 px-4 rounded-lg bg-primary text-on-primary text-sm font-semibold hover:bg-primary-fixed hover:text-on-primary-fixed inline-flex items-center gap-2 transition-colors shadow-[0_0_18px_-3px_rgba(78,222,163,0.35)]"
          >
            <PlusCircle className="w-4 h-4" />
            <span>Create New Goal</span>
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

      {/* Top Portfolio Banner */}
      <div className="relative overflow-hidden rounded-2xl bg-surface-container-low border border-white/5 p-6 shadow-xl">
        <div className="absolute -right-20 -top-20 w-72 h-72 rounded-full bg-primary/10 blur-3xl pointer-events-none" />
        <div className="relative z-10 grid grid-cols-1 md:grid-cols-12 gap-6 items-center">
          <div className="md:col-span-7 flex items-center gap-5">
            <div className="relative w-24 h-24 shrink-0 flex items-center justify-center">
              <svg className="w-full h-full -rotate-90" viewBox="0 0 100 100">
                <circle
                  className="text-surface-container-highest"
                  cx="50"
                  cy="50"
                  r="42"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="9"
                />
                <circle
                  className="text-primary transition-all duration-700"
                  cx="50"
                  cy="50"
                  r="42"
                  fill="none"
                  stroke="currentColor"
                  strokeDasharray={circumference}
                  strokeDashoffset={dashOffset}
                  strokeLinecap="round"
                  strokeWidth="9"
                />
              </svg>
              <div className="absolute flex flex-col items-center">
                <span className="text-lg font-bold text-on-surface tabular-nums">
                  {totals.pct}%
                </span>
                <span className="text-[10px] font-semibold uppercase text-primary">Funded</span>
              </div>
            </div>

            <div>
              <span className="text-[11px] font-semibold uppercase tracking-wider text-on-surface-variant">
                Total Portfolio Target
              </span>
              <div className="flex flex-wrap items-baseline gap-2 mt-1">
                <span className="text-2xl sm:text-3xl font-bold text-on-surface tabular-nums">
                  {formatPaiseToINR(totals.saved)}
                </span>
                <span className="text-sm text-on-surface-variant tabular-nums">
                  / {formatPaiseToINR(totals.target)}
                </span>
              </div>
              <p className="text-xs text-primary mt-1 tabular-nums">
                Remaining Target Gap: {formatPaiseToINR(totals.remaining)}
              </p>
            </div>
          </div>

          <div className="md:col-span-5 flex flex-wrap md:justify-end gap-3">
            <div className="px-4 py-3 rounded-xl bg-surface-container/70 border border-white/5">
              <div className="text-[11px] uppercase tracking-wider text-on-surface-variant">
                Active Goals
              </div>
              <div className="text-xl font-bold text-primary tabular-nums mt-0.5">
                {totals.activeCount}
              </div>
            </div>
            <div className="px-4 py-3 rounded-xl bg-surface-container/70 border border-white/5">
              <div className="text-[11px] uppercase tracking-wider text-on-surface-variant">
                Total Listed
              </div>
              <div className="text-xl font-bold text-on-surface tabular-nums mt-0.5">
                {goals.length}
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Goal Cards Grid */}
      {loading ? (
        <div className="p-10 text-center text-sm text-on-surface-variant">Loading goals...</div>
      ) : goals.length === 0 ? (
        <div className="rounded-xl bg-surface-container-low border border-white/5 p-10 text-center">
          <Flag className="w-8 h-8 text-primary mx-auto mb-3" />
          <p className="text-sm text-on-surface-variant mb-4">
            No savings goals found in this view.
          </p>
          <button
            type="button"
            onClick={() => setCreateOpen(true)}
            className="px-4 py-2 rounded-lg bg-primary text-on-primary text-sm font-semibold hover:bg-primary-fixed"
          >
            Create First Goal
          </button>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-5">
          {goals.map((goal) => {
            const pct = Math.min(100, Math.round((goal.progressPercent || 0) * 10) / 10);
            const isCompleted = goal.status === 'COMPLETED';
            const isPaused = goal.status === 'PAUSED';
            return (
              <div
                key={goal.id}
                className="rounded-xl bg-surface-container-low border border-white/5 hover:bg-surface-container transition-all p-5 flex flex-col justify-between gap-4 shadow-md"
              >
                <div className="space-y-4">
                  <div className="flex items-start justify-between gap-2">
                    <div className="w-11 h-11 rounded-xl bg-primary/10 text-primary flex items-center justify-center">
                      <Flag className="w-5 h-5" />
                    </div>
                    <span
                      className={`px-2.5 py-1 rounded-full text-[11px] font-semibold inline-flex items-center gap-1 ${
                        isCompleted
                          ? 'bg-primary/20 text-primary'
                          : isPaused
                            ? 'bg-surface-container-highest text-on-surface-variant'
                            : 'bg-tertiary/15 text-tertiary'
                      }`}
                    >
                      {isCompleted && <CheckCircle2 className="w-3.5 h-3.5" />}
                      {goal.status}
                    </span>
                  </div>

                  <div>
                    <h3 className="text-lg font-semibold text-on-surface">{goal.title}</h3>
                    <span className="text-xs text-on-surface-variant">
                      {goal.category} {goal.remark ? `· ${goal.remark}` : ''}
                    </span>
                  </div>

                  <div className="bg-surface-container-lowest/80 border border-white/5 rounded-xl p-4 space-y-1">
                    <div className="flex items-center justify-between text-[11px] uppercase tracking-wider">
                      <span className="text-on-surface-variant">Saved</span>
                      <span className="text-primary font-semibold tabular-nums">{pct}%</span>
                    </div>
                    <div className="text-2xl font-bold text-on-surface tabular-nums">
                      {formatPaiseToINR(goal.savedAmountPaise)}
                    </div>
                    <div className="flex items-center justify-between text-xs text-on-surface-variant tabular-nums">
                      <span>Target: {formatPaiseToINR(goal.targetAmountPaise)}</span>
                      <span>{formatPaiseToINR(goal.remainingAmountPaise)} left</span>
                    </div>
                  </div>

                  <div className="space-y-1.5">
                    <div className="w-full h-2 rounded-full bg-surface-container-highest overflow-hidden">
                      <div
                        className={`h-full rounded-full transition-all duration-500 ${
                          isCompleted ? 'bg-primary' : 'bg-tertiary'
                        }`}
                        style={{ width: `${pct}%` }}
                      />
                    </div>
                    <div className="flex justify-between text-[11px] text-on-surface-variant">
                      <span>Target Date: {goal.targetDate || 'Open-ended'}</span>
                    </div>
                  </div>
                </div>

                <div className="flex items-center gap-2 pt-2 border-t border-white/5">
                  <button
                    type="button"
                    disabled={goal.status === 'CANCELLED'}
                    onClick={() => {
                      setFundGoal(goal);
                      setContributionRupees('');
                    }}
                    className="flex-1 py-2 px-3 rounded-lg bg-surface-container-high hover:bg-primary hover:text-on-primary text-on-surface text-xs font-semibold transition-colors disabled:opacity-40"
                  >
                    + Add Funds
                  </button>
                  {!isCompleted && (
                    <button
                      type="button"
                      onClick={() => handleTogglePause(goal)}
                      className="p-2 rounded-lg bg-surface-container-high text-on-surface-variant hover:text-on-surface transition-colors"
                      title={isPaused ? 'Resume goal' : 'Pause goal'}
                    >
                      {isPaused ? <Play className="w-4 h-4" /> : <Pause className="w-4 h-4" />}
                    </button>
                  )}
                  <button
                    type="button"
                    onClick={() => handleDeleteGoal(goal.id)}
                    className="p-2 rounded-lg bg-error-container/25 text-error hover:bg-error-container/50 transition-colors"
                    title="Delete goal"
                  >
                    <Trash2 className="w-4 h-4" />
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* Create Goal Modal */}
      <Modal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        title="Create Savings Goal"
        subtitle="Track progress toward a target amount in integer paise."
      >
        <form onSubmit={handleCreateGoal} className="space-y-4">
          <div>
            <label htmlFor="goal-title" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
              Goal Title
            </label>
            <input
              id="goal-title"
              type="text"
              required
              maxLength={120}
              value={createForm.title}
              onChange={(e) => setCreateForm((p) => ({ ...p, title: e.target.value }))}
              placeholder="Emergency Reserve"
              className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface outline-none focus:border-primary"
            />
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label htmlFor="goal-cat" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
                Category
              </label>
              <input
                id="goal-cat"
                type="text"
                required
                maxLength={80}
                value={createForm.category}
                onChange={(e) => setCreateForm((p) => ({ ...p, category: e.target.value }))}
                className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface outline-none focus:border-primary"
              />
            </div>

            <div>
              <label htmlFor="goal-date" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
                Target Date
              </label>
              <input
                id="goal-date"
                type="date"
                value={createForm.targetDate}
                onChange={(e) => setCreateForm((p) => ({ ...p, targetDate: e.target.value }))}
                className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface outline-none focus:border-primary"
              />
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label htmlFor="goal-target" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
                Target Amount (₹)
              </label>
              <input
                id="goal-target"
                type="number"
                required
                min="1"
                step="0.01"
                value={createForm.targetRupees}
                onChange={(e) => setCreateForm((p) => ({ ...p, targetRupees: e.target.value }))}
                placeholder="50000.00"
                className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface tabular-nums outline-none focus:border-primary"
              />
            </div>

            <div>
              <label htmlFor="goal-init" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
                Initial Saved (₹)
              </label>
              <input
                id="goal-init"
                type="number"
                min="0"
                step="0.01"
                value={createForm.initialSavedRupees}
                onChange={(e) =>
                  setCreateForm((p) => ({ ...p, initialSavedRupees: e.target.value }))
                }
                className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface tabular-nums outline-none focus:border-primary"
              />
            </div>
          </div>

          <div>
            <label htmlFor="goal-remark" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
              Remark
            </label>
            <input
              id="goal-remark"
              type="text"
              maxLength={255}
              value={createForm.remark}
              onChange={(e) => setCreateForm((p) => ({ ...p, remark: e.target.value }))}
              placeholder="6-month liquidity buffer"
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
              {saving ? 'Creating...' : 'Create Goal'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Contribute Modal */}
      <Modal
        open={Boolean(fundGoal)}
        onClose={() => setFundGoal(null)}
        title={`Add Funds to ${fundGoal?.title || ''}`}
        subtitle={`Remaining to target: ${formatPaiseToINR(fundGoal?.remainingAmountPaise ?? 0)}`}
      >
        <form onSubmit={handleContribute} className="space-y-4">
          <div>
            <label htmlFor="goal-contrib" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
              Contribution Amount (₹)
            </label>
            <input
              id="goal-contrib"
              type="number"
              required
              min="0.01"
              step="0.01"
              value={contributionRupees}
              onChange={(e) => setContributionRupees(e.target.value)}
              placeholder="2500.00"
              className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface tabular-nums outline-none focus:border-primary"
            />
          </div>
          <div className="flex items-center justify-end gap-2">
            <button
              type="button"
              onClick={() => setFundGoal(null)}
              className="px-4 py-2 rounded-lg bg-surface-container-high text-on-surface-variant hover:text-on-surface text-sm font-medium"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={saving}
              className="px-4 py-2 rounded-lg bg-primary text-on-primary text-sm font-semibold hover:bg-primary-fixed disabled:opacity-60"
            >
              {saving ? 'Allocating...' : 'Allocate Funds'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
}

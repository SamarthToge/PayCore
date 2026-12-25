import { useCallback, useEffect, useState } from 'react';
import {
  ArrowUpRight,
  CheckCircle2,
  Copy,
  KeyRound,
  Lock,
  PlusCircle,
  RefreshCw,
  Send,
  ShieldCheck,
  Wallet as WalletIcon,
} from 'lucide-react';
import { StatusBanner } from '../components/StatusBanner';
import { useAuth } from '../context/useAuth';
import { createIdempotencyKey, financeApi } from '../services/api';
import { formatPaiseToINR, formatUtcDateTime, rupeesToPaise } from '../utils/currency';

export function WalletPage() {
  const { user, isAdmin } = useAuth();
  const [wallet, setWallet] = useState(null);
  const [ledger, setLedger] = useState([]);
  const [reconciliation, setReconciliation] = useState(null);
  const [loading, setLoading] = useState(true);
  const [provisioning, setProvisioning] = useState(false);
  const [error, setError] = useState(null);
  const [success, setSuccess] = useState(null);
  const [copiedUuid, setCopiedUuid] = useState(false);

  // Top-up order & Razorpay verification form
  const [topUpRupees, setTopUpRupees] = useState('500.00');
  const [activeOrder, setActiveOrder] = useState(null);
  const [verifyForm, setVerifyForm] = useState({
    razorpayPaymentId: '',
    razorpaySignature: '',
  });
  const [topUpLoading, setTopUpLoading] = useState(false);

  // P2P transfer form with explicit Idempotency-Key control
  const [transferForm, setTransferForm] = useState({
    recipientUserId: '',
    amountRupees: '',
    description: '',
    idempotencyKey: createIdempotencyKey('xfer'),
  });
  const [transferLoading, setTransferLoading] = useState(false);
  const [lastTransfer, setLastTransfer] = useState(null);

  const loadWalletState = useCallback(async () => {
    try {
      const w = await financeApi.getMyWallet();
      setWallet(w);
      const entries = await financeApi.getMyWalletLedger();
      setLedger(entries || []);
      if (isAdmin) {
        const rec = await financeApi.reconcileWallets();
        setReconciliation(rec);
      }
      setError(null);
    } catch (err) {
      if (err.status === 404) {
        setWallet(null);
        setLedger([]);
        setError(null);
      } else {
        setError(err.message || 'Failed to load wallet state.');
      }
    } finally {
      setLoading(false);
    }
  }, [isAdmin]);

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const w = await financeApi.getMyWallet();
        if (!active) return;
        setWallet(w);
        const entries = await financeApi.getMyWalletLedger();
        if (!active) return;
        setLedger(entries || []);
        if (isAdmin) {
          const rec = await financeApi.reconcileWallets();
          if (active) setReconciliation(rec);
        }
        setError(null);
      } catch (err) {
        if (!active) return;
        if (err.status === 404) {
          setWallet(null);
          setLedger([]);
          setError(null);
        } else {
          setError(err.message || 'Failed to load wallet state.');
        }
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, [isAdmin]);

  const handleProvisionWallet = async () => {
    setProvisioning(true);
    setError(null);
    try {
      const created = await financeApi.createWallet();
      setWallet(created);
      setSuccess(`Closed-loop wallet ${created.walletNumber} activated.`);
      setLoading(true);
      await loadWalletState();
    } catch (err) {
      setError(err.message || 'Unable to provision wallet.');
    } finally {
      setProvisioning(false);
    }
  };

  const handleCreateTopUpOrder = async (e) => {
    e.preventDefault();
    const amountPaise = rupeesToPaise(topUpRupees);
    if (amountPaise <= 0) {
      setError('Top-up amount must be greater than ₹0.');
      return;
    }

    setTopUpLoading(true);
    setError(null);
    setSuccess(null);
    try {
      const order = await financeApi.createTopUpOrder({ amountPaise, currency: 'INR' });
      setActiveOrder(order);
      setVerifyForm({
        razorpayPaymentId: `pay_test_${Date.now().toString(36)}`,
        razorpaySignature: '',
      });
      setSuccess(
        `Test-mode order ${order.razorpayOrderId} created. Complete HMAC-SHA256 verification below to credit your wallet.`,
      );
    } catch (err) {
      setError(err.message || 'Failed to create top-up order.');
    } finally {
      setTopUpLoading(false);
    }
  };

  const handleVerifyTopUp = async (e) => {
    e.preventDefault();
    if (!activeOrder) return;
    setTopUpLoading(true);
    setError(null);
    setSuccess(null);
    try {
      const entry = await financeApi.verifyTopUp(
        {
          razorpayOrderId: activeOrder.razorpayOrderId,
          razorpayPaymentId: verifyForm.razorpayPaymentId.trim(),
          razorpaySignature: verifyForm.razorpaySignature.trim(),
        },
        createIdempotencyKey('topup'),
      );
      setActiveOrder(null);
      setVerifyForm({ razorpayPaymentId: '', razorpaySignature: '' });
      setSuccess(
        `Top-up credited: +${formatPaiseToINR(entry.amountPaise)}. New balance: ${formatPaiseToINR(entry.balanceAfterPaise)}.`,
      );
      setLoading(true);
      await loadWalletState();
    } catch (err) {
      setError(err.message || 'Payment signature verification failed.');
    } finally {
      setTopUpLoading(false);
    }
  };

  const handleP2PTransfer = async (e) => {
    e.preventDefault();
    const amountPaise = rupeesToPaise(transferForm.amountRupees);
    if (amountPaise <= 0) {
      setError('Transfer amount must be greater than ₹0.');
      return;
    }

    setTransferLoading(true);
    setError(null);
    setSuccess(null);
    try {
      const res = await financeApi.transferWallet(
        {
          recipientUserId: transferForm.recipientUserId.trim(),
          amountPaise,
          description: transferForm.description.trim() || null,
        },
        transferForm.idempotencyKey.trim(),
      );
      setLastTransfer(res);
      setSuccess(
        `Transfer committed (${res.transactionGroupId}). Sender balance: ${formatPaiseToINR(res.senderBalanceAfterPaise)}.`,
      );
      setLoading(true);
      await loadWalletState();
    } catch (err) {
      setError(err.message || 'P2P transfer failed.');
    } finally {
      setTransferLoading(false);
    }
  };

  const copyMyUserId = async () => {
    const idToCopy = wallet?.userId || user?.id;
    if (!idToCopy || !navigator.clipboard) return;
    await navigator.clipboard.writeText(idToCopy);
    setCopiedUuid(true);
    setTimeout(() => setCopiedUuid(false), 1800);
  };

  return (
    <div className="flex flex-col gap-6 pb-8">
      {/* Header */}
      <div className="flex flex-col md:flex-row md:items-end justify-between gap-4">
        <div>
          <div className="flex items-center gap-2 text-primary text-[11px] font-semibold uppercase tracking-widest mb-1">
            <Lock className="w-3.5 h-3.5" />
            <span>Phase 2 Closed-Loop Double-Entry Engine</span>
          </div>
          <h1 className="text-2xl sm:text-3xl font-semibold text-on-surface tracking-tight">
            Closed-Loop Wallet &amp; P2P Transfers
          </h1>
          <p className="text-sm text-on-surface-variant mt-1">
            Ordered pessimistic row locks, Idempotency-Key replay safety, and paired DEBIT/CREDIT ledger entries.
          </p>
        </div>

        <button
          type="button"
          onClick={() => {
            setLoading(true);
            loadWalletState();
          }}
          className="h-10 px-4 rounded-lg bg-surface-container-low border border-white/10 text-on-surface-variant hover:text-on-surface hover:bg-surface-container-high text-sm font-medium inline-flex items-center gap-2 self-start md:self-auto"
        >
          <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
          <span>Refresh Wallet</span>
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

      {loading && !wallet ? (
        <div className="p-10 text-center text-sm text-on-surface-variant">
          Loading wallet telemetry...
        </div>
      ) : !wallet ? (
        <div className="rounded-2xl bg-surface-container-low border border-white/10 p-8 text-center max-w-xl mx-auto">
          <div className="w-14 h-14 rounded-2xl bg-primary/15 border border-primary/30 flex items-center justify-center text-primary mx-auto mb-4">
            <WalletIcon className="w-7 h-7" />
          </div>
          <h2 className="text-xl font-semibold text-on-surface">Provision Your PayCore Wallet</h2>
          <p className="text-sm text-on-surface-variant mt-2 mb-6">
            Activate your closed-loop INR wallet to run Razorpay test-mode top-ups and atomic P2P transfers protected by idempotency keys.
          </p>
          <button
            type="button"
            disabled={provisioning}
            onClick={handleProvisionWallet}
            className="px-5 py-2.5 rounded-lg bg-primary text-on-primary text-sm font-semibold hover:bg-primary-fixed hover:text-on-primary-fixed inline-flex items-center gap-2 transition-colors disabled:opacity-60"
          >
            <PlusCircle className="w-4 h-4" />
            <span>{provisioning ? 'Provisioning...' : 'Activate INR Wallet'}</span>
          </button>
        </div>
      ) : (
        <>
          {/* Wallet Hero Card */}
          <div className="relative overflow-hidden rounded-2xl bg-surface-container-low border border-white/10 p-6 shadow-xl">
            <div className="absolute -right-24 -top-24 w-80 h-80 rounded-full bg-primary/10 blur-3xl pointer-events-none" />
            <div className="relative z-10 flex flex-col lg:flex-row lg:items-center justify-between gap-6">
              <div>
                <div className="flex items-center gap-2.5 mb-2">
                  <span className="px-2.5 py-0.5 rounded-full bg-primary/15 text-primary text-[11px] font-semibold uppercase">
                    {wallet.status}
                  </span>
                  <span className="text-xs font-mono text-on-surface-variant">
                    {wallet.walletNumber}
                  </span>
                </div>
                <div className="text-4xl font-bold text-on-surface tabular-nums tracking-tight">
                  {formatPaiseToINR(wallet.balancePaise)}
                </div>
                <div className="flex flex-wrap items-center gap-2 mt-3 text-xs text-on-surface-variant">
                  <span>Recipient User UUID:</span>
                  <code className="px-2 py-0.5 rounded bg-surface-container-lowest text-on-surface font-mono">
                    {wallet.userId}
                  </code>
                  <button
                    type="button"
                    onClick={copyMyUserId}
                    className="inline-flex items-center gap-1 px-2 py-0.5 rounded bg-surface-container-high hover:text-primary transition-colors"
                  >
                    <Copy className="w-3 h-3" />
                    <span>{copiedUuid ? 'Copied' : 'Copy'}</span>
                  </button>
                </div>
              </div>

              <div className="grid grid-cols-2 gap-3 shrink-0">
                <div className="p-4 rounded-xl bg-surface-container-lowest/80 border border-white/5">
                  <span className="text-[11px] uppercase tracking-wider text-on-surface-variant">
                    Currency
                  </span>
                  <div className="text-lg font-bold text-on-surface mt-0.5">{wallet.currency}</div>
                </div>
                <div className="p-4 rounded-xl bg-surface-container-lowest/80 border border-white/5">
                  <span className="text-[11px] uppercase tracking-wider text-on-surface-variant">
                    Ledger Entries
                  </span>
                  <div className="text-lg font-bold text-primary tabular-nums mt-0.5">
                    {ledger.length}
                  </div>
                </div>
              </div>
            </div>
          </div>

          {/* Action Grid: Top-Up + P2P Transfer */}
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
            {/* Razorpay Test-Mode Top-Up */}
            <div className="bg-surface-container-low border border-white/5 rounded-xl p-6 flex flex-col gap-4">
              <div>
                <span className="text-[11px] font-semibold uppercase tracking-wider text-tertiary">
                  Razorpay Test Mode
                </span>
                <h2 className="text-lg font-semibold text-on-surface">Top Up Wallet</h2>
                <p className="text-xs text-on-surface-variant mt-0.5">
                  Creates a server-side order and verifies HMAC-SHA256 signatures before crediting.
                </p>
              </div>

              <form onSubmit={handleCreateTopUpOrder} className="flex flex-col sm:flex-row gap-3">
                <input
                  type="number"
                  required
                  min="1"
                  step="0.01"
                  aria-label="Top-up amount in INR"
                  value={topUpRupees}
                  onChange={(e) => setTopUpRupees(e.target.value)}
                  placeholder="500.00"
                  className="flex-1 h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface tabular-nums outline-none focus:border-primary"
                />
                <button
                  type="submit"
                  disabled={topUpLoading}
                  className="h-10 px-4 rounded-lg bg-surface-container-high hover:bg-tertiary hover:text-on-tertiary text-on-surface text-sm font-semibold transition-colors disabled:opacity-60"
                >
                  Create Test Order
                </button>
              </form>

              {activeOrder && (
                <form
                  onSubmit={handleVerifyTopUp}
                  className="p-4 rounded-xl bg-surface-container-lowest/80 border border-tertiary/30 space-y-3"
                >
                  <div className="flex items-center justify-between text-xs">
                    <span className="font-mono text-tertiary">{activeOrder.razorpayOrderId}</span>
                    <span className="font-semibold text-on-surface tabular-nums">
                      {formatPaiseToINR(activeOrder.amountPaise)}
                    </span>
                  </div>

                  <div>
                    <label htmlFor="rzp-pay-id" className="block text-[11px] font-semibold uppercase tracking-wider text-on-surface-variant mb-1">
                      Razorpay Payment ID
                    </label>
                    <input
                      id="rzp-pay-id"
                      type="text"
                      required
                      value={verifyForm.razorpayPaymentId}
                      onChange={(e) =>
                        setVerifyForm((p) => ({ ...p, razorpayPaymentId: e.target.value }))
                      }
                      className="w-full h-9 px-3 rounded-lg bg-surface-container border border-white/10 text-xs font-mono text-on-surface outline-none focus:border-primary"
                    />
                  </div>

                  <div>
                    <label htmlFor="rzp-sig" className="block text-[11px] font-semibold uppercase tracking-wider text-on-surface-variant mb-1">
                      HMAC-SHA256 Signature
                    </label>
                    <input
                      id="rzp-sig"
                      type="text"
                      required
                      value={verifyForm.razorpaySignature}
                      onChange={(e) =>
                        setVerifyForm((p) => ({ ...p, razorpaySignature: e.target.value }))
                      }
                      placeholder="Hex HMAC-SHA256(orderId|paymentId)"
                      className="w-full h-9 px-3 rounded-lg bg-surface-container border border-white/10 text-xs font-mono text-on-surface outline-none focus:border-primary"
                    />
                  </div>

                  <button
                    type="submit"
                    disabled={topUpLoading}
                    className="w-full h-9 rounded-lg bg-primary text-on-primary text-xs font-semibold hover:bg-primary-fixed disabled:opacity-60"
                  >
                    {topUpLoading ? 'Verifying...' : 'Verify Signature & Credit Wallet'}
                  </button>
                </form>
              )}
            </div>

            {/* P2P Internal Transfer */}
            <div className="bg-surface-container-low border border-white/5 rounded-xl p-6 flex flex-col gap-4">
              <div>
                <span className="text-[11px] font-semibold uppercase tracking-wider text-primary">
                  Atomic P2P Transfer
                </span>
                <h2 className="text-lg font-semibold text-on-surface">Send to Peer Wallet</h2>
                <p className="text-xs text-on-surface-variant mt-0.5">
                  Uses ordered pessimistic locks and an explicit Idempotency-Key header.
                </p>
              </div>

              <form onSubmit={handleP2PTransfer} className="space-y-3">
                <div>
                  <label htmlFor="xfer-recipient" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1">
                    Recipient User UUID
                  </label>
                  <input
                    id="xfer-recipient"
                    type="text"
                    required
                    value={transferForm.recipientUserId}
                    onChange={(e) =>
                      setTransferForm((p) => ({ ...p, recipientUserId: e.target.value }))
                    }
                    placeholder="xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx"
                    className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-xs font-mono text-on-surface outline-none focus:border-primary"
                  />
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <div>
                    <label htmlFor="xfer-amt" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1">
                      Amount (₹)
                    </label>
                    <input
                      id="xfer-amt"
                      type="number"
                      required
                      min="0.01"
                      step="0.01"
                      value={transferForm.amountRupees}
                      onChange={(e) =>
                        setTransferForm((p) => ({ ...p, amountRupees: e.target.value }))
                      }
                      placeholder="100.00"
                      className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface tabular-nums outline-none focus:border-primary"
                    />
                  </div>
                  <div>
                    <label htmlFor="xfer-note" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1">
                      Description
                    </label>
                    <input
                      id="xfer-note"
                      type="text"
                      maxLength={255}
                      value={transferForm.description}
                      onChange={(e) =>
                        setTransferForm((p) => ({ ...p, description: e.target.value }))
                      }
                      placeholder="Dinner split"
                      className="w-full h-10 px-3.5 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface outline-none focus:border-primary"
                    />
                  </div>
                </div>

                <div>
                  <div className="flex items-center justify-between mb-1">
                    <label htmlFor="xfer-idem" className="text-xs font-semibold uppercase tracking-wider text-on-surface-variant inline-flex items-center gap-1">
                      <KeyRound className="w-3.5 h-3.5 text-primary" />
                      Idempotency-Key
                    </label>
                    <button
                      type="button"
                      onClick={() =>
                        setTransferForm((p) => ({
                          ...p,
                          idempotencyKey: createIdempotencyKey('xfer'),
                        }))
                      }
                      className="text-[11px] font-semibold text-primary hover:underline"
                    >
                      Generate New Key
                    </button>
                  </div>
                  <input
                    id="xfer-idem"
                    type="text"
                    required
                    maxLength={128}
                    value={transferForm.idempotencyKey}
                    onChange={(e) =>
                      setTransferForm((p) => ({ ...p, idempotencyKey: e.target.value }))
                    }
                    className="w-full h-9 px-3 rounded-lg bg-surface-container-lowest border border-white/10 text-xs font-mono text-on-surface-variant outline-none focus:border-primary"
                  />
                </div>

                <button
                  type="submit"
                  disabled={transferLoading}
                  className="w-full h-10 rounded-lg bg-primary text-on-primary text-sm font-semibold hover:bg-primary-fixed hover:text-on-primary-fixed inline-flex items-center justify-center gap-2 transition-colors disabled:opacity-60"
                >
                  <Send className="w-4 h-4" />
                  <span>{transferLoading ? 'Executing Transfer...' : 'Send Atomic P2P Transfer'}</span>
                </button>
              </form>

              {lastTransfer && (
                <div className="p-3 rounded-lg bg-primary-container/10 border border-primary/25 text-xs text-primary flex items-center justify-between">
                  <span>Last Group ID: {lastTransfer.transactionGroupId}</span>
                  <span className="font-semibold tabular-nums">
                    {formatPaiseToINR(lastTransfer.amountPaise)}
                  </span>
                </div>
              )}
            </div>
          </div>

          {/* Double-Entry Ledger History */}
          <div className="bg-surface-container-low border border-white/5 rounded-xl p-6">
            <div className="flex items-center justify-between mb-4">
              <div>
                <h2 className="text-lg font-semibold text-on-surface">Double-Entry Ledger</h2>
                <p className="text-xs text-on-surface-variant">
                  Append-only immutable audit log of wallet credits and debits
                </p>
              </div>
              <span className="px-2.5 py-1 rounded-full bg-surface-container-highest text-[11px] font-semibold text-on-surface-variant">
                {ledger.length} entries
              </span>
            </div>

            {ledger.length === 0 ? (
              <div className="p-6 rounded-xl bg-surface-container-lowest/70 text-center text-sm text-on-surface-variant">
                No wallet ledger entries yet. Top up or execute a P2P transfer above.
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm border-collapse">
                  <thead>
                    <tr className="text-on-surface-variant text-[11px] uppercase tracking-wider bg-surface-container-lowest/60">
                      <th className="py-2.5 px-3 font-semibold">Timestamp</th>
                      <th className="py-2.5 px-3 font-semibold">Operation</th>
                      <th className="py-2.5 px-3 font-semibold">Polarity</th>
                      <th className="py-2.5 px-3 font-semibold">Group / Reference</th>
                      <th className="py-2.5 px-3 font-semibold text-right">Amount</th>
                      <th className="py-2.5 px-3 font-semibold text-right">Balance After</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-white/5">
                    {ledger.map((entry) => {
                      const isCredit = entry.entryType === 'CREDIT';
                      return (
                        <tr key={entry.id} className="hover:bg-surface-container-high/40">
                          <td className="py-3 px-3 text-xs text-on-surface-variant whitespace-nowrap tabular-nums">
                            {formatUtcDateTime(entry.createdAt)}
                          </td>
                          <td className="py-3 px-3">
                            <div className="font-semibold text-on-surface">
                              {entry.operationType}
                            </div>
                            {entry.description && (
                              <div className="text-xs text-on-surface-variant">
                                {entry.description}
                              </div>
                            )}
                          </td>
                          <td className="py-3 px-3">
                            <span
                              className={`inline-flex items-center gap-1 px-2 py-0.5 rounded text-[11px] font-semibold ${
                                isCredit
                                  ? 'bg-primary-container/20 text-primary'
                                  : 'bg-error-container/30 text-error'
                              }`}
                            >
                              {!isCredit && <ArrowUpRight className="w-3 h-3" />}
                              {entry.entryType}
                            </span>
                          </td>
                          <td className="py-3 px-3 text-xs font-mono text-on-surface-variant">
                            {entry.externalReference || entry.transactionGroupId}
                          </td>
                          <td
                            className={`py-3 px-3 text-right font-semibold tabular-nums whitespace-nowrap ${
                              isCredit ? 'text-primary' : 'text-error'
                            }`}
                          >
                            {isCredit ? '+' : '-'}
                            {formatPaiseToINR(entry.amountPaise)}
                          </td>
                          <td className="py-3 px-3 text-right font-semibold text-on-surface tabular-nums whitespace-nowrap">
                            {formatPaiseToINR(entry.balanceAfterPaise)}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </div>

          {/* Admin Reconciliation Panel */}
          {isAdmin && reconciliation && (
            <div className="bg-surface-container-low border border-primary/20 rounded-xl p-6 space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-2">
                  <ShieldCheck className="w-5 h-5 text-primary" />
                  <h2 className="text-lg font-semibold text-on-surface">
                    Admin Closed-Loop Reconciliation
                  </h2>
                </div>
                <span
                  className={`inline-flex items-center gap-1 px-3 py-1 rounded-full text-xs font-semibold ${
                    reconciliation.balanced
                      ? 'bg-primary/20 text-primary'
                      : 'bg-error-container/40 text-error'
                  }`}
                >
                  <CheckCircle2 className="w-3.5 h-3.5" />
                  {reconciliation.balanced ? 'ZERO DRIFT BALANCED' : 'IMBALANCE DETECTED'}
                </span>
              </div>

              <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-xs">
                <div className="p-3 rounded-lg bg-surface-container-lowest/80">
                  <span className="text-on-surface-variant">Total Balances</span>
                  <div className="text-base font-bold text-on-surface tabular-nums mt-1">
                    {formatPaiseToINR(reconciliation.totalWalletBalancesPaise)}
                  </div>
                </div>
                <div className="p-3 rounded-lg bg-surface-container-lowest/80">
                  <span className="text-on-surface-variant">Top-Up Credits</span>
                  <div className="text-base font-bold text-primary tabular-nums mt-1">
                    {formatPaiseToINR(reconciliation.totalTopUpCreditsPaise)}
                  </div>
                </div>
                <div className="p-3 rounded-lg bg-surface-container-lowest/80">
                  <span className="text-on-surface-variant">Closed-Loop Drift</span>
                  <div className="text-base font-bold text-tertiary tabular-nums mt-1">
                    {formatPaiseToINR(reconciliation.closedLoopDriftPaise)}
                  </div>
                </div>
                <div className="p-3 rounded-lg bg-surface-container-lowest/80">
                  <span className="text-on-surface-variant">P2P Imbalance</span>
                  <div className="text-base font-bold text-on-surface tabular-nums mt-1">
                    {formatPaiseToINR(reconciliation.p2pImbalancePaise)}
                  </div>
                </div>
              </div>
            </div>
          )}
        </>
      )}
    </div>
  );
}

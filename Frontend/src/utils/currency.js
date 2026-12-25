/**
 * Formats an integer-paise amount into localized INR currency (e.g. "₹1,250.50").
 */
export function formatPaiseToINR(paise, { showPlus = false } = {}) {
  const numeric = Number(paise ?? 0);
  const absRupees = Math.abs(numeric) / 100;
  const formatted = new Intl.NumberFormat('en-IN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(absRupees);

  if (numeric < 0) {
    return `-₹${formatted}`;
  }
  if (showPlus && numeric > 0) {
    return `+₹${formatted}`;
  }
  return `₹${formatted}`;
}

/**
 * Splits a formatted paise value into whole-rupee display and ".pp" decimal suffix for hero KPI styling.
 */
export function splitPaiseDisplay(paise) {
  const numeric = Number(paise ?? 0);
  const sign = numeric < 0 ? '-' : '';
  const abs = Math.abs(numeric);
  const whole = Math.floor(abs / 100);
  const rem = String(abs % 100).padStart(2, '0');
  const formattedWhole = new Intl.NumberFormat('en-IN').format(whole);
  return {
    prefix: `${sign}₹${formattedWhole}`,
    decimals: `.${rem}`,
  };
}

/**
 * Converts a user-entered Rupee decimal string or number into strictly integer paise.
 */
export function rupeesToPaise(rupeeInput) {
  const parsed = Number.parseFloat(String(rupeeInput ?? '').trim());
  if (!Number.isFinite(parsed) || parsed <= 0) {
    return 0;
  }
  return Math.round(parsed * 100);
}

/**
 * Converts integer paise back to a plain 2-decimal rupee string for form inputs.
 */
export function paiseToRupeeInput(paise) {
  const numeric = Number(paise ?? 0);
  return (numeric / 100).toFixed(2);
}

export function formatUtcDate(isoString) {
  if (!isoString) return '—';
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return isoString;
  return date.toLocaleDateString('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
  });
}

export function formatUtcDateTime(isoString) {
  if (!isoString) return '—';
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return isoString;
  return date.toLocaleString('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function currentYearMonth() {
  const now = new Date();
  const year = now.getUTCFullYear();
  const month = String(now.getUTCMonth() + 1).padStart(2, '0');
  return `${year}-${month}`;
}

import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ArrowRight, Landmark, Lock, Mail } from 'lucide-react';
import { StatusBanner } from '../components/StatusBanner';
import { useAuth } from '../context/useAuth';

export function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setLoading(true);
    setError(null);
    try {
      await login(email.trim(), password);
      navigate('/dashboard', { replace: true });
    } catch (err) {
      setError(err.message || 'Authentication failed. Check your email and password.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-background text-on-surface relative overflow-hidden flex items-center justify-center p-4">
      <div className="absolute -top-36 left-1/4 w-[480px] h-[320px] bg-primary/10 rounded-full blur-[120px] pointer-events-none" />
      <div className="absolute -bottom-32 right-1/5 w-[400px] h-[280px] bg-tertiary-container/15 rounded-full blur-[110px] pointer-events-none" />

      <div className="relative z-10 w-full max-w-md rounded-2xl bg-surface-container-low/90 backdrop-blur-xl border border-white/10 shadow-2xl p-7 sm:p-8">
        <div className="flex items-center justify-between mb-6">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-primary/15 border border-primary/30 flex items-center justify-center text-primary">
              <Landmark className="w-5 h-5" />
            </div>
            <div>
              <h1 className="text-xl font-semibold text-on-surface tracking-tight">PayCore</h1>
              <p className="text-xs text-on-surface-variant">Personal Finance &amp; Closed-Loop Wallet</p>
            </div>
          </div>
          <span className="px-2.5 py-0.5 rounded-full bg-primary/15 text-primary text-[11px] font-semibold uppercase tracking-wider">
            JWT Auth
          </span>
        </div>

        <div className="mb-6">
          <h2 className="text-2xl font-semibold text-on-surface tracking-tight">Welcome back</h2>
          <p className="text-sm text-on-surface-variant mt-1">
            Sign in with your PayCore credentials to access your ledger and wallet.
          </p>
        </div>

        <div className="mb-5">
          <StatusBanner error={error} onDismiss={() => setError(null)} />
        </div>

        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label htmlFor="login-email" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
              Email Address
            </label>
            <div className="relative">
              <Mail className="w-4 h-4 text-outline absolute left-3.5 top-1/2 -translate-y-1/2" />
              <input
                id="login-email"
                type="email"
                required
                autoComplete="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="alex@paycore.local"
                className="w-full h-11 pl-10 pr-4 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface placeholder:text-outline outline-none focus:border-primary focus:ring-1 focus:ring-primary/40 transition-all"
              />
            </div>
          </div>

          <div>
            <label htmlFor="login-password" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
              Password
            </label>
            <div className="relative">
              <Lock className="w-4 h-4 text-outline absolute left-3.5 top-1/2 -translate-y-1/2" />
              <input
                id="login-password"
                type="password"
                required
                autoComplete="current-password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="Enter your password"
                className="w-full h-11 pl-10 pr-4 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface placeholder:text-outline outline-none focus:border-primary focus:ring-1 focus:ring-primary/40 transition-all"
              />
            </div>
          </div>

          <button
            type="submit"
            disabled={loading}
            className="w-full h-11 flex items-center justify-center gap-2 rounded-lg bg-primary text-on-primary font-semibold text-sm hover:bg-primary-fixed hover:text-on-primary-fixed transition-colors shadow-[0_0_20px_-4px_rgba(78,222,163,0.4)] disabled:opacity-60"
          >
            <span>{loading ? 'Signing in...' : 'Sign In'}</span>
            {!loading && <ArrowRight className="w-4 h-4" />}
          </button>
        </form>

        <p className="mt-6 text-center text-sm text-on-surface-variant">
          New to PayCore?{' '}
          <Link to="/signup" className="text-primary font-semibold hover:underline">
            Create an account
          </Link>
        </p>
      </div>
    </div>
  );
}

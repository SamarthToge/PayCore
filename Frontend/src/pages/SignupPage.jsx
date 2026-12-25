import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ArrowRight, Landmark, Lock, Mail, Shield, User } from 'lucide-react';
import { StatusBanner } from '../components/StatusBanner';
import { useAuth } from '../context/useAuth';

export function SignupPage() {
  const { signup } = useAuth();
  const navigate = useNavigate();
  const [form, setForm] = useState({
    name: '',
    email: '',
    password: '',
    confirmPassword: '',
    role: 'USER',
  });
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [success, setSuccess] = useState(null);

  const handleChange = (e) => {
    const { name, value } = e.target;
    setForm((prev) => ({ ...prev, [name]: value }));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError(null);
    setSuccess(null);

    if (form.password !== form.confirmPassword) {
      setError('Passwords do not match. Please verify.');
      return;
    }

    setLoading(true);
    try {
      await signup({
        name: form.name,
        email: form.email,
        password: form.password,
        role: form.role,
      });
      setSuccess('Account created successfully. Redirecting to sign in...');
      setTimeout(() => {
        navigate('/login', { replace: true });
      }, 900);
    } catch (err) {
      setError(err.message || 'Registration failed. Please try again.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-background text-on-surface relative overflow-hidden flex items-center justify-center p-4">
      <div className="absolute -top-36 left-1/4 w-[480px] h-[320px] bg-primary/10 rounded-full blur-[120px] pointer-events-none" />
      <div className="absolute -bottom-32 right-1/5 w-[400px] h-[280px] bg-secondary/15 rounded-full blur-[110px] pointer-events-none" />

      <div className="relative z-10 w-full max-w-md rounded-2xl bg-surface-container-low/90 backdrop-blur-xl border border-white/10 shadow-2xl p-7 sm:p-8">
        <div className="flex items-center justify-between mb-6">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-primary/15 border border-primary/30 flex items-center justify-center text-primary">
              <Landmark className="w-5 h-5" />
            </div>
            <div>
              <h1 className="text-xl font-semibold text-on-surface tracking-tight">PayCore</h1>
              <p className="text-xs text-on-surface-variant">Create Financial Workspace</p>
            </div>
          </div>
          <span className="px-2.5 py-0.5 rounded-full bg-secondary/15 text-secondary text-[11px] font-semibold uppercase tracking-wider">
            Register
          </span>
        </div>

        <div className="mb-5">
          <StatusBanner
            error={error}
            success={success}
            onDismiss={() => {
              setError(null);
              setSuccess(null);
            }}
          />
        </div>

        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label htmlFor="signup-name" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
              Full Name
            </label>
            <div className="relative">
              <User className="w-4 h-4 text-outline absolute left-3.5 top-1/2 -translate-y-1/2" />
              <input
                id="signup-name"
                name="name"
                type="text"
                required
                value={form.name}
                onChange={handleChange}
                placeholder="Samarth Toge"
                className="w-full h-11 pl-10 pr-4 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface placeholder:text-outline outline-none focus:border-primary focus:ring-1 focus:ring-primary/40 transition-all"
              />
            </div>
          </div>

          <div>
            <label htmlFor="signup-email" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
              Email Address
            </label>
            <div className="relative">
              <Mail className="w-4 h-4 text-outline absolute left-3.5 top-1/2 -translate-y-1/2" />
              <input
                id="signup-email"
                name="email"
                type="email"
                required
                value={form.email}
                onChange={handleChange}
                placeholder="samarth@paycore.local"
                className="w-full h-11 pl-10 pr-4 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface placeholder:text-outline outline-none focus:border-primary focus:ring-1 focus:ring-primary/40 transition-all"
              />
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label htmlFor="signup-password" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
                Password
              </label>
              <div className="relative">
                <Lock className="w-4 h-4 text-outline absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  id="signup-password"
                  name="password"
                  type="password"
                  required
                  minLength={6}
                  value={form.password}
                  onChange={handleChange}
                  placeholder="Min 6 chars"
                  className="w-full h-11 pl-9 pr-3 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface placeholder:text-outline outline-none focus:border-primary focus:ring-1 focus:ring-primary/40 transition-all"
                />
              </div>
            </div>

            <div>
              <label htmlFor="signup-confirm" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
                Confirm
              </label>
              <div className="relative">
                <Lock className="w-4 h-4 text-outline absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  id="signup-confirm"
                  name="confirmPassword"
                  type="password"
                  required
                  minLength={6}
                  value={form.confirmPassword}
                  onChange={handleChange}
                  placeholder="Repeat"
                  className="w-full h-11 pl-9 pr-3 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface placeholder:text-outline outline-none focus:border-primary focus:ring-1 focus:ring-primary/40 transition-all"
                />
              </div>
            </div>
          </div>

          <div>
            <label htmlFor="signup-role" className="block text-xs font-semibold uppercase tracking-wider text-on-surface-variant mb-1.5">
              Account Role
            </label>
            <div className="relative">
              <Shield className="w-4 h-4 text-outline absolute left-3.5 top-1/2 -translate-y-1/2" />
              <select
                id="signup-role"
                name="role"
                value={form.role}
                onChange={handleChange}
                className="w-full h-11 pl-10 pr-4 rounded-lg bg-surface-container-lowest border border-white/10 text-sm text-on-surface outline-none focus:border-primary focus:ring-1 focus:ring-primary/40 transition-all"
              >
                <option value="USER">Standard User (Personal Finance + Wallet)</option>
                <option value="ADMIN">Admin (Includes Ledger Reconciliation)</option>
              </select>
            </div>
          </div>

          <button
            type="submit"
            disabled={loading}
            className="w-full h-11 flex items-center justify-center gap-2 rounded-lg bg-primary text-on-primary font-semibold text-sm hover:bg-primary-fixed hover:text-on-primary-fixed transition-colors shadow-[0_0_20px_-4px_rgba(78,222,163,0.4)] disabled:opacity-60"
          >
            <span>{loading ? 'Creating Account...' : 'Create PayCore Account'}</span>
            {!loading && <ArrowRight className="w-4 h-4" />}
          </button>
        </form>

        <p className="mt-6 text-center text-sm text-on-surface-variant">
          Already registered?{' '}
          <Link to="/login" className="text-primary font-semibold hover:underline">
            Sign in
          </Link>
        </p>
      </div>
    </div>
  );
}

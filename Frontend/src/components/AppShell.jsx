import { useState } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import {
  ArrowLeftRight,
  Landmark,
  LayoutGrid,
  LogOut,
  Menu,
  PiggyBank,
  Search,
  ShieldCheck,
  Users,
  Wallet,
  X,
} from 'lucide-react';
import { useAuth } from '../context/useAuth';

const NAV_ITEMS = [
  { to: '/dashboard', label: 'Dashboard', icon: LayoutGrid },
  { to: '/transactions', label: 'Transactions Ledger', icon: ArrowLeftRight },
  { to: '/goals', label: 'Financial Goals', icon: PiggyBank },
  { to: '/loans', label: 'Loans & Peer Debts', icon: Users },
  { to: '/wallet', label: 'Closed-Loop Wallet', icon: Wallet },
];

export function AppShell() {
  const { user, isAdmin, logout } = useAuth();
  const navigate = useNavigate();
  const [mobileNavOpen, setMobileNavOpen] = useState(false);
  const [globalQuery, setGlobalQuery] = useState('');

  const displayName = user?.name || user?.email?.split('@')[0] || 'PayCore User';
  const initials = displayName
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase() || '')
    .join('');

  const handleGlobalSearch = (e) => {
    e.preventDefault();
    const trimmed = globalQuery.trim();
    if (!trimmed) return;
    navigate(`/transactions?q=${encodeURIComponent(trimmed)}`);
    setMobileNavOpen(false);
  };

  const handleLogout = async () => {
    await logout();
    navigate('/login', { replace: true });
  };

  const sidebarContent = (
    <div className="flex flex-col justify-between h-full py-6">
      <div className="flex flex-col gap-6">
        <div className="px-6 flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <div className="w-9 h-9 rounded-lg bg-primary/15 border border-primary/30 flex items-center justify-center text-primary shadow-[0_0_18px_-4px_rgba(78,222,163,0.4)]">
              <Landmark className="w-5 h-5" />
            </div>
            <div>
              <span className="text-lg font-semibold text-on-surface tracking-tight block leading-none">
                PayCore
              </span>
              <span className="text-[10px] font-semibold uppercase tracking-widest text-on-surface-variant">
                Ledger &amp; Wallet
              </span>
            </div>
          </div>
          <span className="px-2 py-0.5 rounded-full bg-primary-container/20 text-primary text-[11px] font-semibold tracking-wider uppercase">
            {isAdmin ? 'ADMIN' : 'PRO'}
          </span>
        </div>

        <div className="px-4">
          <button
            type="button"
            onClick={() => {
              navigate('/wallet');
              setMobileNavOpen(false);
            }}
            className="w-full flex items-center justify-center gap-2 bg-primary text-on-primary text-sm font-semibold py-2.5 px-4 rounded-lg hover:bg-primary-fixed hover:text-on-primary-fixed transition-colors shadow-[0_0_18px_-3px_rgba(16,185,129,0.35)]"
          >
            <Wallet className="w-4 h-4" />
            <span>Instant P2P Transfer</span>
          </button>
        </div>

        <div className="px-4 flex flex-col gap-1.5">
          <div className="px-3 pb-1 text-[11px] font-semibold uppercase tracking-wider text-on-surface-variant">
            Portfolios &amp; Telemetry
          </div>
          <nav className="flex flex-col gap-1">
            {NAV_ITEMS.map(({ to, label, icon }) => {
              const NavIcon = icon;
              return (
                <NavLink
                  key={to}
                  to={to}
                  onClick={() => setMobileNavOpen(false)}
                  className={({ isActive }) =>
                    `flex items-center gap-3 px-3.5 py-2.5 rounded-lg text-sm transition-colors ${
                      isActive
                        ? 'bg-surface-container-high text-primary font-semibold'
                        : 'text-on-surface-variant hover:bg-surface-container-high/70 hover:text-on-surface font-medium'
                    }`
                  }
                >
                  <NavIcon className="w-4 h-4 shrink-0" />
                  <span>{label}</span>
                </NavLink>
              );
            })}
          </nav>
        </div>
      </div>

      <div className="px-4 flex flex-col gap-3">
        <div className="p-3 rounded-lg bg-surface-container-low border border-white/5 flex items-center justify-between">
          <div className="flex items-center gap-2">
            <span className="w-2 h-2 rounded-full bg-primary animate-pulse" />
            <span className="text-xs font-medium text-on-surface-variant">Integer-Paise Mode</span>
          </div>
          <span className="text-[11px] font-semibold text-primary">INR</span>
        </div>

        <button
          type="button"
          onClick={handleLogout}
          className="flex items-center gap-2.5 px-3.5 py-2.5 rounded-lg text-sm font-medium text-on-surface-variant hover:bg-error-container/25 hover:text-error transition-colors"
        >
          <LogOut className="w-4 h-4" />
          <span>Sign Out</span>
        </button>
      </div>
    </div>
  );

  return (
    <div className="min-h-screen bg-background text-on-surface">
      {/* Desktop Sidebar */}
      <aside className="hidden lg:block fixed left-0 top-0 h-full w-72 bg-surface-container-lowest border-r border-white/5 z-40">
        {sidebarContent}
      </aside>

      {/* Mobile Drawer */}
      {mobileNavOpen && (
        <div className="lg:hidden fixed inset-0 z-50 flex">
          <div
            className="fixed inset-0 bg-surface-container-lowest/80 backdrop-blur-sm"
            onClick={() => setMobileNavOpen(false)}
          />
          <aside className="relative w-72 max-w-[85vw] h-full bg-surface-container-lowest border-r border-white/10 z-10">
            <button
              type="button"
              onClick={() => setMobileNavOpen(false)}
              className="absolute right-3 top-4 p-1.5 rounded-lg text-on-surface-variant hover:text-on-surface"
              aria-label="Close navigation"
            >
              <X className="w-5 h-5" />
            </button>
            {sidebarContent}
          </aside>
        </div>
      )}

      {/* Main Column */}
      <div className="lg:pl-72">
        <header className="sticky top-0 h-16 bg-surface-container-lowest/80 backdrop-blur-xl border-b border-white/5 z-30 flex items-center justify-between gap-4 px-4 sm:px-6">
          <div className="flex items-center gap-3 flex-1 max-w-md">
            <button
              type="button"
              onClick={() => setMobileNavOpen(true)}
              className="lg:hidden p-2 rounded-lg text-on-surface-variant hover:bg-surface-container-high hover:text-on-surface"
              aria-label="Open menu"
            >
              <Menu className="w-5 h-5" />
            </button>

            <form onSubmit={handleGlobalSearch} className="relative w-full">
              <Search className="w-4 h-4 text-outline absolute left-3 top-1/2 -translate-y-1/2" />
              <input
                type="text"
                value={globalQuery}
                onChange={(e) => setGlobalQuery(e.target.value)}
                placeholder="Search transactions or categories..."
                className="w-full h-10 pl-9 pr-4 rounded-lg bg-surface-container-low border border-white/5 text-sm text-on-surface placeholder:text-outline outline-none focus:border-primary/60 focus:ring-1 focus:ring-primary/40 transition-all"
              />
            </form>
          </div>

          <div className="flex items-center gap-3">
            <div className="hidden sm:flex flex-col items-end">
              <span className="text-sm font-semibold text-on-surface leading-tight">
                {displayName}
              </span>
              <span className="inline-flex items-center gap-1 text-[11px] font-medium text-primary">
                <ShieldCheck className="w-3.5 h-3.5" />
                {user?.email || 'JWT Authenticated'}
              </span>
            </div>
            <div className="w-9 h-9 rounded-full bg-primary/15 border border-primary/30 flex items-center justify-center text-xs font-bold text-primary">
              {initials || 'PC'}
            </div>
          </div>
        </header>

        <main className="relative min-h-[calc(100vh-4rem)] px-4 sm:px-6 lg:px-8 py-6 max-w-[1440px] mx-auto">
          <Outlet />
        </main>
      </div>
    </div>
  );
}

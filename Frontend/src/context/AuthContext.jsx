import { useCallback, useMemo, useState } from 'react';
import {
  authApi,
  clearSession,
  getStoredAccessToken,
  getStoredUser,
} from '../services/api';
import { AuthContext } from './authContextObject.js';

export function AuthProvider({ children }) {
  const [accessToken, setAccessToken] = useState(() => getStoredAccessToken());
  const [user, setUser] = useState(() => getStoredUser());

  const login = useCallback(async (email, password) => {
    const data = await authApi.login(email, password);
    setAccessToken(data.accessToken || getStoredAccessToken());
    setUser(data.user || getStoredUser());
    return data;
  }, []);

  const signup = useCallback(async (payload) => {
    return authApi.signup(payload);
  }, []);

  const logout = useCallback(async () => {
    await authApi.logout();
    clearSession();
    setAccessToken(null);
    setUser(null);
  }, []);

  const isAdmin = useMemo(() => {
    const roles = user?.roles || [];
    return roles.some((role) => {
      const name = typeof role === 'string' ? role : role?.name;
      return name === 'ROLE_ADMIN' || name === 'ADMIN';
    });
  }, [user]);

  const value = useMemo(
    () => ({
      accessToken,
      user,
      isAuthenticated: Boolean(accessToken),
      isAdmin,
      login,
      signup,
      logout,
    }),
    [accessToken, user, isAdmin, login, signup, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

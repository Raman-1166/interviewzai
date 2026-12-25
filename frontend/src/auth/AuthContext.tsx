import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { ensureCsrfCookie } from '../api/client';
import { api } from '../api/endpoints';
import type { UserDto } from '../api/types';

interface AuthContextValue {
  user: UserDto | null;
  loading: boolean;
  login: (email: string, password: string) => Promise<UserDto>;
  register: (email: string, password: string, displayName: string) => Promise<UserDto>;
  logout: () => Promise<void>;
  refreshUser: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserDto | null>(null);
  const [loading, setLoading] = useState(true);
  const queryClient = useQueryClient();

  const refreshUser = useCallback(async () => {
    try {
      const me = await api.auth.me();
      setUser(me);
    } catch {
      setUser(null);
    }
  }, []);

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        await ensureCsrfCookie();
      } catch {
        // Backend may still be booting.
      }
      try {
        const me = await api.auth.me();
        if (active) setUser(me);
      } catch {
        if (active) setUser(null);
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, []);

  const login = useCallback(async (email: string, password: string) => {
    await ensureCsrfCookie();
    const u = await api.auth.login({ email, password });
    queryClient.clear();
    setUser(u);
    return u;
  }, [queryClient]);

  const register = useCallback(async (email: string, password: string, displayName: string) => {
    await ensureCsrfCookie();
    const u = await api.auth.register({ email, password, displayName });
    queryClient.clear();
    setUser(u);
    return u;
  }, [queryClient]);

  const logout = useCallback(async () => {
    try {
      await api.auth.logout();
    } finally {
      queryClient.clear();
      setUser(null);
    }
  }, [queryClient]);

  return (
    <AuthContext.Provider value={{ user, loading, login, register, logout, refreshUser }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}

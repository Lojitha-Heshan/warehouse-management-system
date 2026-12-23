"use client";

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useState,
  type ReactNode,
} from "react";
import { setAccessTokenProvider } from "@/lib/api-client";
import {
  extractAuthUser,
  getKeycloak,
  getValidAccessToken,
  initKeycloak,
  loginWithKeycloak,
  logoutFromKeycloak,
  type AuthUser,
} from "@/lib/keycloak";

export type AuthStatus =
  | "loading"
  | "authenticated"
  | "unauthenticated"
  | "error";

export interface AuthContextValue {
  status: AuthStatus;
  user: AuthUser | null;
  error: string | null;
  login: () => Promise<void>;
  logout: () => Promise<void>;
  getToken: (minValiditySeconds?: number) => Promise<string | undefined>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [status, setStatus] = useState<AuthStatus>("loading");
  const [user, setUser] = useState<AuthUser | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    const kc = getKeycloak();

    const syncAuthenticated = () => {
      if (!active) return;
      if (kc.authenticated) {
        setUser(extractAuthUser(kc));
        setError(null);
        setStatus("authenticated");
      } else {
        setUser(null);
        setStatus("unauthenticated");
      }
    };

    setAccessTokenProvider(getValidAccessToken);

    kc.onAuthSuccess = syncAuthenticated;
    kc.onAuthRefreshSuccess = syncAuthenticated;
    kc.onAuthLogout = () => {
      if (!active) return;
      setUser(null);
      setStatus("unauthenticated");
    };
    kc.onTokenExpired = () => {
      void kc
        .updateToken(30)
        .then(() => {
          syncAuthenticated();
        })
        .catch(() => {
          if (!active) return;
          setUser(null);
          setStatus("unauthenticated");
        });
    };

    initKeycloak()
      .then((authenticated) => {
        if (!active) return;
        if (authenticated) {
          syncAuthenticated();
        } else {
          setUser(null);
          setStatus("unauthenticated");
        }
      })
      .catch((err: unknown) => {
        if (!active) return;
        setUser(null);
        setError(
          err instanceof Error
            ? err.message
            : "Unable to initialize Keycloak session."
        );
        setStatus("error");
      });

    return () => {
      active = false;
      setAccessTokenProvider(null);
      kc.onAuthSuccess = undefined;
      kc.onAuthRefreshSuccess = undefined;
      kc.onAuthLogout = undefined;
      kc.onTokenExpired = undefined;
    };
  }, []);

  const login = useCallback(async () => {
    setError(null);
    try {
      await loginWithKeycloak();
    } catch (err: unknown) {
      setError(
        err instanceof Error
          ? err.message
          : "Failed to redirect to Keycloak login."
      );
    }
  }, []);

  const logout = useCallback(async () => {
    setError(null);
    try {
      await logoutFromKeycloak();
    } catch (err: unknown) {
      setError(
        err instanceof Error ? err.message : "Failed to sign out of Keycloak."
      );
    }
  }, []);

  return (
    <AuthContext.Provider
      value={{
        status,
        user,
        error,
        login,
        logout,
        getToken: getValidAccessToken,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error("useAuth must be used inside <AuthProvider>.");
  }
  return ctx;
}
export function notifySessionExpired() {
  if (typeof window !== 'undefined') {
    window.dispatchEvent(new CustomEvent('scwms:session-expired'));
  }
}

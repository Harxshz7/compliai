"use client";

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
} from "react";
import { useRouter } from "next/navigation";

import { ApiError, authApi, errorMessage } from "@/lib/api/client";
import type { User } from "@/lib/api/types";
import { clearTokens } from "@/lib/auth/cookies";

type SessionStatus = "loading" | "authenticated" | "unauthenticated";

type SessionValue = {
  status: SessionStatus;
  user: User | null;
  /** Non-null when the session could not be loaded for a reason other than 401. */
  error: string | null;
  hasRole: (roles: string[]) => boolean;
  signOut: () => Promise<void>;
  reload: () => void;
};

const SessionContext = createContext<SessionValue | null>(null);

export function SessionProvider({ children }: { children: React.ReactNode }) {
  const router = useRouter();
  const [status, setStatus] = useState<SessionStatus>("loading");
  const [user, setUser] = useState<User | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setStatus("loading");
    setError(null);

    authApi
      .me()
      .then((me) => {
        if (cancelled) {
          return;
        }
        setUser(me);
        setStatus("authenticated");
      })
      .catch((cause: unknown) => {
        if (cancelled) {
          return;
        }
        setUser(null);
        setStatus("unauthenticated");
        if (cause instanceof ApiError && cause.status === 401) {
          clearTokens();
          router.replace("/login");
          return;
        }
        setError(errorMessage(cause));
      });

    return () => {
      cancelled = true;
    };
  }, [router, attempt]);

  const signOut = useCallback(async () => {
    try {
      await authApi.logout();
    } finally {
      clearTokens();
      setUser(null);
      setStatus("unauthenticated");
      router.replace("/login");
      router.refresh();
    }
  }, [router]);

  const hasRole = useCallback(
    (roles: string[]) =>
      !!user && roles.some((role) => user.roles.includes(role)),
    [user],
  );

  const value = useMemo<SessionValue>(
    () => ({
      status,
      user,
      error,
      hasRole,
      signOut,
      reload: () => setAttempt((current) => current + 1),
    }),
    [status, user, error, hasRole, signOut],
  );

  return (
    <SessionContext.Provider value={value}>{children}</SessionContext.Provider>
  );
}

export function useSession(): SessionValue {
  const context = useContext(SessionContext);
  if (!context) {
    throw new Error("useSession must be used inside a SessionProvider");
  }
  return context;
}

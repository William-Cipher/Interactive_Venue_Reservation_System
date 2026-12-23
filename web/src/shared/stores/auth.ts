import { defineStore } from "pinia";
import { http, TOKEN_KEY } from "../api/http";
import type { AuthToken, CurrentUser, Role } from "../api/types";

export const useAuthStore = defineStore("auth", {
  state: () => ({ token: localStorage.getItem(TOKEN_KEY) as string | null, user: null as CurrentUser | null }),
  getters: {
    isLoggedIn: (s) => Boolean(s.token),
    roles: (s) => s.user?.roles || [],
    isSystemAdmin: (s) => Boolean(s.user?.roles.includes("SYSTEM_ADMIN")),
    isAdmin: (s) => Boolean(s.user?.roles.some((r) => r === "VENUE_ADMIN" || r === "SYSTEM_ADMIN"))
  },
  actions: {
    applyToken(token: string) { this.token = token; localStorage.setItem(TOKEN_KEY, token); },
    async login(payload: { account: string; password: string }) {
      const data = await http<AuthToken>({ method: "POST", url: "/auth/login", data: payload, skipErrorToast: true });
      this.applyToken(data.accessToken); this.user = data.user;
      return data.user;
    },
    async register(payload: { account: string; password: string; name: string; campusId: string; campusIdentity: "STUDENT" | "TEACHER" }) {
      const data = await http<AuthToken>({ method: "POST", url: "/auth/register", data: payload, skipErrorToast: true });
      this.applyToken(data.accessToken); this.user = data.user;
      return data.user;
    },
    async fetchMe() {
      if (!this.token) return null;
      this.user = await http<CurrentUser>({ method: "GET", url: "/auth/me", skipErrorToast: true });
      return this.user;
    },
    hasAnyRole(roles?: Role[]) { return !roles || roles.length === 0 || (this.user ? roles.some((r) => this.user!.roles.includes(r)) : false); },
    logout() { this.token = null; this.user = null; localStorage.removeItem(TOKEN_KEY); }
  }
});

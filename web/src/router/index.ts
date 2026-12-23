import { createRouter, createWebHistory } from "vue-router";
import { useAuthStore } from "@/shared";
import { portalRoutes } from "@/modules/portal";
import { adminRoutes } from "@/modules/admin";

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    ...portalRoutes,
    ...adminRoutes,
    { path: "/403", component: () => import("@/views/Forbidden.vue"), meta: { title: "无权访问", requiresAuth: false } }
  ]
});

router.beforeEach(async (to) => {
  document.title = to.meta.title ? `${to.meta.title} · CIVRS` : "CIVRS 校园互动场地预约系统";
  const auth = useAuthStore();
  if (!to.meta.requiresAuth) {
    if (to.path === "/login" && auth.isLoggedIn) return { path: "/" };
    return true;
  }
  if (!auth.token) return { path: "/login", query: { redirect: to.fullPath } };
  if (!auth.user) {
    try { await auth.fetchMe(); }
    catch { auth.logout(); return { path: "/login", query: { redirect: to.fullPath } }; }
  }
  if (to.meta.roles && !auth.hasAnyRole(to.meta.roles)) return { path: "/403" };
  return true;
});

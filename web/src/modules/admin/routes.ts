import type { RouteRecordRaw } from "vue-router";
import AdminLayout from "./layouts/AdminLayout.vue";

export const adminRoutes: RouteRecordRaw[] = [
  {
    path: "/admin",
    component: AdminLayout,
    meta: { requiresAuth: true, roles: ["VENUE_ADMIN", "SYSTEM_ADMIN"], layout: "admin", title: "管理工作台" },
    children: [
      { path: "", redirect: "/admin/stats" },
      { path: "stats", component: () => import("./views/Dashboard.vue"), meta: { title: "统计看板" } },
      { path: "venues", component: () => import("./views/VenuesAdmin.vue"), meta: { title: "场地与负责人" } },
      { path: "slots", component: () => import("./views/SlotsAdmin.vue"), meta: { title: "时段管理" } },
      { path: "approvals", component: () => import("./views/ApprovalsAdmin.vue"), meta: { title: "预约审核" } },
      { path: "users", component: () => import("./views/UsersAdmin.vue"), meta: { title: "用户与角色", roles: ["SYSTEM_ADMIN"] } },
      { path: "checkins", component: () => import("./views/CheckinAdmin.vue"), meta: { title: "签到核验" } },
      { path: "reviews", component: () => import("./views/ReviewsAdmin.vue"), meta: { title: "评价审核" } },
      { path: "announcements", component: () => import("./views/AnnouncementsAdmin.vue"), meta: { title: "公告管理", roles: ["SYSTEM_ADMIN"] } }
    ]
  }
];

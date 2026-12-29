import type { RouteRecordRaw } from "vue-router";
import PortalLayout from "./layouts/PortalLayout.vue";

export const portalRoutes: RouteRecordRaw[] = [
  { path: "/login", component: () => import("./views/Login.vue"), meta: { title: "登录", requiresAuth: false, layout: "user" } },
  { path: "/register", component: () => import("./views/Register.vue"), meta: { title: "注册", requiresAuth: false, layout: "user" } },
  {
    path: "/",
    component: PortalLayout,
    meta: { requiresAuth: true, layout: "user" },
    children: [
      { path: "", component: () => import("./views/VenueList.vue"), meta: { title: "预约场地" } },
      { path: "venues/:id", component: () => import("./views/VenueDetail.vue"), meta: { title: "场地详情" } },
      { path: "reservations", component: () => import("./views/MyReservations.vue"), meta: { title: "我的预约" } },
      { path: "reservations/:id", component: () => import("./views/ReservationDetail.vue"), meta: { title: "预约详情" } },
      { path: "my-pairings", component: () => import("./views/MyPairings.vue"), meta: { title: "我的拼场" } },
      { path: "my-waitlists", component: () => import("./views/MyWaitlists.vue"), meta: { title: "我的候补" } },
      { path: "notifications", component: () => import("./views/Notifications.vue"), meta: { title: "通知与公告" } }
    ]
  }
];

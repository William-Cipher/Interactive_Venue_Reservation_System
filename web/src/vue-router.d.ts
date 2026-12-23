import type { Role } from "@/shared/api/types";

declare module "vue-router" {
  interface RouteMeta {
    title?: string;
    requiresAuth?: boolean;
    roles?: Role[];
    layout?: "user" | "admin";
  }
}
export {};

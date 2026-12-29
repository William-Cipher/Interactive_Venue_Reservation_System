<template>
  <el-container class="portal-shell">
    <el-header class="portal-header">
      <div class="portal-nav-left">
        <router-link to="/" class="brand">CIVRS 校园场地预约</router-link>
        <el-menu mode="horizontal" :ellipsis="false" router :default-active="$route.path" class="top-menu">
          <el-menu-item index="/">预约场地</el-menu-item>
          <el-menu-item index="/reservations">我的预约</el-menu-item>
          <el-menu-item index="/my-waitlists">我的候补</el-menu-item>
          <el-menu-item index="/my-pairings">我的拼场</el-menu-item>
          <el-menu-item index="/notifications">通知与公告</el-menu-item>
        </el-menu>
      </div>
      <div class="portal-nav-right">
        <el-badge :value="unread" :hidden="unread === 0" :max="99" class="bell-badge">
          <el-button circle title="通知" @click="$router.push('/notifications')"><el-icon><Bell /></el-icon></el-button>
        </el-badge>
        <el-button v-if="auth.isAdmin" link type="primary" @click="$router.push('/admin')">进入管理端</el-button>
        <el-dropdown @command="onCommand">
          <span class="user-chip">{{ auth.user?.name || "用户" }}</span>
          <template #dropdown><el-dropdown-menu><el-dropdown-item command="logout">退出登录</el-dropdown-item></el-dropdown-menu></template>
        </el-dropdown>
      </div>
    </el-header>
    <el-main class="portal-main"><router-view /></el-main>
  </el-container>
</template>
<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from "vue";
import { Bell } from "@element-plus/icons-vue";
import { useRouter } from "vue-router";
import { useAuthStore } from "@/shared";
import { portalApi } from "../api";

const auth = useAuthStore();
const router = useRouter();
const unread = ref(0);
let timer: ReturnType<typeof setInterval> | null = null;
let controller: AbortController | null = null;

async function refreshUnread() {
  if (document.visibilityState !== "visible" || !auth.token) return;
  controller?.abort();
  controller = new AbortController();
  try { unread.value = (await portalApi.unread()).count; } catch { /* background polling is silent */ }
}
function onVisibility() { if (document.visibilityState === "visible") refreshUnread(); }
function onCommand(cmd: string) {
  if (cmd === "logout") { auth.logout(); router.push("/login"); }
}
onMounted(() => { refreshUnread(); timer = setInterval(refreshUnread, 30000); document.addEventListener("visibilitychange", onVisibility); });
onBeforeUnmount(() => { if (timer) clearInterval(timer); controller?.abort(); document.removeEventListener("visibilitychange", onVisibility); });
</script>
<style scoped>
.portal-shell { min-height: 100vh; }
.portal-header { display: flex; justify-content: space-between; align-items: center; background: #fff; border-bottom: 1px solid #e2e8f0; padding: 0 32px; height: 64px; }
.portal-nav-left, .portal-nav-right { display: flex; align-items: center; gap: 22px; }
.top-menu { border-bottom: none; min-width: 520px; }
.portal-main { padding: 0; }
.bell-badge :deep(.el-button) { font-size: 16px; }
.user-chip { cursor: pointer; font-weight: 500; }
</style>

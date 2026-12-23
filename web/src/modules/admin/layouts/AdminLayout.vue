<template>
  <el-container style="min-height:100vh">
    <el-aside width="230px" class="admin-aside">
      <div class="admin-logo">CIVRS 管理工作台</div>
      <el-menu router :default-active="$route.path" background-color="#0f172a" text-color="#cbd5e1" active-text-color="#60a5fa">
        <el-menu-item index="/admin/stats">统计看板</el-menu-item>
        <el-menu-item index="/admin/venues">场地与负责人</el-menu-item>
        <el-menu-item index="/admin/slots">时段管理</el-menu-item>
        <el-menu-item index="/admin/approvals">预约审核</el-menu-item>
        <el-menu-item v-if="auth.isSystemAdmin" index="/admin/users">用户与角色</el-menu-item>
        <el-menu-item index="/admin/checkins">签到核验</el-menu-item>
        <el-menu-item index="/admin/reviews">评价审核</el-menu-item>
        <el-menu-item v-if="auth.isSystemAdmin" index="/admin/announcements">公告管理</el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header class="admin-header">
        <span class="muted">角色：{{ (auth.user?.roles || []).join(" / ") }}</span>
        <div style="display:flex;gap:12px;align-items:center">
          <el-button link type="primary" @click="$router.push('/')">返回用户端</el-button>
          <span>{{ auth.user?.name }}</span>
          <el-button link type="danger" @click="logout">退出</el-button>
        </div>
      </el-header>
      <el-main style="padding:0"><router-view /></el-main>
    </el-container>
  </el-container>
</template>
<script setup lang="ts">
import { useRouter } from "vue-router";
import { useAuthStore } from "@/shared";
const auth = useAuthStore(); const router = useRouter();
function logout() { auth.logout(); router.push("/login"); }
</script>
<style scoped>
.admin-aside { background: #0f172a; }
.admin-logo { height: 64px; line-height: 64px; text-align: center; color: #fff; font-weight: 700; font-size: 18px; }
.admin-aside .el-menu { border-right: none; }
.admin-header { background: #fff; border-bottom: 1px solid #e2e8f0; display: flex; justify-content: space-between; align-items: center; }
</style>

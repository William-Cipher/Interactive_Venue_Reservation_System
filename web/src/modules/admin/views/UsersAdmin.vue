<template>
  <PageContainer title="用户与角色管理" subtitle="仅系统管理员可访问；禁用账号会使已有 token 立即失效" :loading="loading" :error="error" @retry="load">
    <div class="toolbar"><el-input v-model="keyword" placeholder="账号 / 姓名 / 学工号" clearable style="width:260px" @keyup.enter="load" /><el-button type="primary" @click="load">查询</el-button></div>
    <el-table :data="items" border stripe>
      <el-table-column prop="account" label="账号" width="130" /><el-table-column prop="name" label="姓名" width="120" /><el-table-column prop="campusId" label="学号/工号" width="130" />
      <el-table-column label="角色" min-width="220"><template #default="{ row }"><el-tag v-for="r in row.roles" :key="r" size="small" style="margin-right:6px">{{ r }}</el-tag></template></el-table-column>
      <el-table-column label="状态" width="100"><template #default="{ row }"><StatusTag kind="review" :value="row.status" /></template></el-table-column>
      <el-table-column label="操作" width="200"><template #default="{ row }">
        <el-button link type="primary" @click="openRoles(row)">角色</el-button>
        <el-button v-if="row.status === 'ACTIVE'" link type="danger" @click="toggle(row, 'DISABLED')">禁用</el-button>
        <el-button v-else link type="success" @click="toggle(row, 'ACTIVE')">启用</el-button>
      </template></el-table-column>
    </el-table>
    <el-dialog v-model="roleDialog" title="编辑用户角色" width="440px">
      <el-checkbox-group v-model="rolesDraft"><el-checkbox value="USER">USER（预约用户）</el-checkbox><el-checkbox value="VENUE_ADMIN">VENUE_ADMIN（场地管理员）</el-checkbox><el-checkbox value="SYSTEM_ADMIN">SYSTEM_ADMIN（系统管理员）</el-checkbox></el-checkbox-group>
      <template #footer><el-button @click="roleDialog=false">取消</el-button><el-button type="primary" @click="saveRoles">保存</el-button></template>
    </el-dialog>
  </PageContainer>
</template>
<script setup lang="ts">
import { onMounted, ref } from "vue";
import { ElMessage, PageContainer, StatusTag, confirmAction } from "@/shared";
import type { UserAdminVO } from "@/shared";
import { adminApi } from "../api";

const items = ref<UserAdminVO[]>([]); const keyword = ref(""); const loading = ref(false); const error = ref<string | null>(null);
const roleDialog = ref(false); const current = ref<UserAdminVO | null>(null); const rolesDraft = ref<string[]>([]);
async function load() { loading.value = true; error.value = null; try { items.value = (await adminApi.users({ keyword: keyword.value || undefined, page: 1, pageSize: 100 })).items; } catch (e) { error.value = e instanceof Error ? e.message : "加载失败"; } finally { loading.value = false; } }
async function toggle(row: UserAdminVO, st: "ACTIVE" | "DISABLED") { if (!(await confirmAction({ title: "修改账号状态", message: `确认${st === "ACTIVE" ? "启用" : "禁用"}账号 ${row.account}？` }))) return; await adminApi.userStatus(row.id, st, row.version); await load(); }
function openRoles(row: UserAdminVO) { current.value = row; rolesDraft.value = [...row.roles]; roleDialog.value = true; }
async function saveRoles() { if (!current.value || !rolesDraft.value.length) { ElMessage.warning("至少保留一个角色"); return; } await adminApi.userRoles(current.value.id, rolesDraft.value, current.value.version); roleDialog.value = false; ElMessage.success("角色已更新"); await load(); }
onMounted(load);
</script>

<template>
  <PageContainer title="评价审核" subtitle="被隐藏的评价不会出现在公开列表，也不会计入场地平均分" :loading="loading" :error="error" @retry="load">
    <el-table :data="items" border stripe>
      <el-table-column prop="venueId" label="场地 ID" width="90" /><el-table-column prop="authorName" label="公开昵称" width="110" /><el-table-column prop="userAccount" label="账号" width="110" />
      <el-table-column prop="rating" label="评分" width="80" /><el-table-column prop="content" label="内容" min-width="260" show-overflow-tooltip />
      <el-table-column label="状态" width="100"><template #default="{ row }"><StatusTag kind="review" :value="row.status" /></template></el-table-column>
      <el-table-column label="操作" width="120"><template #default="{ row }">
        <el-button v-if="row.status === 'PUBLISHED'" link type="danger" @click="toggle(row, 'HIDDEN')">隐藏</el-button>
        <el-button v-else link type="success" @click="toggle(row, 'PUBLISHED')">恢复</el-button>
      </template></el-table-column>
    </el-table>
  </PageContainer>
</template>
<script setup lang="ts">
import { onMounted, ref } from "vue";
import { ElMessage, PageContainer, StatusTag, confirmAction } from "@/shared";
import type { ReviewAdminVO } from "@/shared";
import { adminApi } from "../api";
const items = ref<ReviewAdminVO[]>([]); const loading = ref(false); const error = ref<string | null>(null);
async function load() { loading.value = true; error.value = null; try { items.value = (await adminApi.reviews({ page: 1, pageSize: 100 })).items; } catch (e) { error.value = e instanceof Error ? e.message : "加载失败"; } finally { loading.value = false; } }
async function toggle(row: ReviewAdminVO, status: "PUBLISHED" | "HIDDEN") { if (!(await confirmAction({ title: "评价状态调整", message: `确认将这条评价设为 ${status}？` }))) return; await adminApi.moderateReview(row.id, status, row.version); ElMessage.success("已更新"); await load(); }
onMounted(load);
</script>

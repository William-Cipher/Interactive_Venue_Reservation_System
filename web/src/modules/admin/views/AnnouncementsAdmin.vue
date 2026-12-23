<template>
  <PageContainer title="公共公告管理" subtitle="仅系统管理员可维护；公告独立于个人通知未读数" :loading="loading" :error="error" @retry="load">
    <template #actions><el-button type="primary" @click="openCreate">新建公告</el-button></template>
    <el-table :data="items" border stripe>
      <el-table-column prop="title" label="标题" min-width="220" /><el-table-column prop="status" label="状态" width="110" />
      <el-table-column prop="startAt" label="生效时间" min-width="200" /><el-table-column prop="endAt" label="失效时间" min-width="200" />
      <el-table-column label="操作" width="100"><template #default="{ row }"><el-button link type="primary" @click="openEdit(row)">编辑</el-button></template></el-table-column>
    </el-table>
    <el-dialog v-model="dialog" title="编辑公告" width="600px">
      <el-form label-width="100px">
        <el-form-item label="标题"><el-input v-model="form.title" /></el-form-item>
        <el-form-item label="正文"><el-input v-model="form.content" type="textarea" rows="5" /></el-form-item>
        <el-form-item label="开始时间"><el-date-picker v-model="form.startLocal" type="datetime" value-format="YYYY-MM-DDTHH:mm" format="YYYY-MM-DD HH:mm" style="width:100%" /></el-form-item>
        <el-form-item label="结束时间"><el-date-picker v-model="form.endLocal" type="datetime" value-format="YYYY-MM-DDTHH:mm" format="YYYY-MM-DD HH:mm" style="width:100%" /></el-form-item>
        <el-form-item label="状态"><el-select v-model="form.status" style="width:200px"><el-option label="草稿 DRAFT" value="DRAFT" /><el-option label="发布 PUBLISHED" value="PUBLISHED" /><el-option label="下线 OFFLINE" value="OFFLINE" /></el-select></el-form-item>
      </el-form>
      <template #footer><el-button @click="dialog=false">取消</el-button><el-button type="primary" @click="save">保存</el-button></template>
    </el-dialog>
  </PageContainer>
</template>
<script setup lang="ts">
import { onMounted, reactive, ref } from "vue";
import { ElMessage, PageContainer } from "@/shared";
import { isoToLocalInput, localInputToIso } from "@/shared/utils/datetime";
import type { AnnouncementAdminVO } from "@/shared";
import { adminApi } from "../api";

const items = ref<AnnouncementAdminVO[]>([]); const loading = ref(false); const error = ref<string | null>(null); const dialog = ref(false);
const form = reactive({ id: "", title: "", content: "", startLocal: "", endLocal: "", status: "DRAFT", version: 0 });
async function load() { loading.value = true; error.value = null; try { items.value = (await adminApi.announcements(1, 50)).items; } catch (e) { error.value = e instanceof Error ? e.message : "加载失败"; } finally { loading.value = false; } }
function openCreate() { Object.assign(form, { id: "", title: "", content: "", startLocal: "", endLocal: "", status: "DRAFT", version: 0 }); dialog.value = true; }
function openEdit(a: AnnouncementAdminVO) { Object.assign(form, { id: a.id, title: a.title, content: a.content, startLocal: isoToLocalInput(a.startAt), endLocal: isoToLocalInput(a.endAt), status: a.status, version: a.version }); dialog.value = true; }
async function save() {
  const body = { title: form.title, content: form.content, startAt: localInputToIso(form.startLocal), endAt: localInputToIso(form.endLocal), status: form.status };
  if (form.id) await adminApi.updateAnnouncement(form.id, { ...body, version: form.version }); else await adminApi.createAnnouncement(body);
  dialog.value = false; ElMessage.success("已保存"); await load();
}
onMounted(load);
</script>

<template>
  <PageContainer title="场地与负责人管理" subtitle="场地不物理删除；负责人变更会同步授予/回收场管角色" :loading="loading" :error="error" @retry="load">
    <template #actions><el-button v-if="auth.isSystemAdmin" type="primary" @click="openCreate">新建场地</el-button></template>
    <el-table :data="items" border stripe>
      <el-table-column prop="name" label="场地名称" min-width="180" /><el-table-column prop="type" label="类型" width="120" />
      <el-table-column prop="location" label="位置" min-width="150" /><el-table-column prop="capacity" label="容量" width="80" />
      <el-table-column label="状态" width="110"><template #default="{ row }"><StatusTag kind="venue" :value="row.status" /></template></el-table-column>
      <el-table-column label="操作" width="330"><template #default="{ row }">
        <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
        <el-button v-if="auth.isSystemAdmin" link type="primary" @click="openManagers(row)">负责人</el-button>
        <el-button v-if="row.status !== 'OPEN'" link type="success" @click="changeStatus(row, 'OPEN')">开放</el-button>
        <el-button v-if="row.status === 'OPEN'" link type="warning" @click="changeStatus(row, 'MAINTENANCE')">维护</el-button>
        <el-button v-if="row.status !== 'CLOSED'" link type="danger" @click="changeStatus(row, 'CLOSED')">关闭</el-button>
      </template></el-table-column>
    </el-table>

    <el-dialog v-model="dialog" :title="form.id ? '编辑场地' : '新建场地'" width="680px">
      <el-form label-width="110px">
        <el-form-item label="场地名称"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="类型 / 位置"><div style="display:flex;gap:10px"><el-input v-model="form.type" placeholder="类型" /><el-input v-model="form.location" placeholder="位置" /></div></el-form-item>
        <el-form-item label="容量"><el-input-number v-model="form.capacity" :min="1" /></el-form-item>
        <el-form-item label="开放时间"><div style="display:flex;gap:10px;align-items:center"><el-input v-model="form.openTime" style="width:120px" /> 至 <el-input v-model="form.closeTime" style="width:120px" /></div></el-form-item>
        <el-form-item label="预约规则">
          <div style="display:flex;gap:12px;flex-wrap:wrap;align-items:center">
            <span>最多提前</span><el-input-number v-model="form.maxAdvanceDays" :min="1" :max="60" /><span>天</span>
            <span>提前取消</span><el-input-number v-model="form.cancelBeforeMinutes" :min="0" /><span>分钟</span>
            <span>单次上限</span><el-input-number v-model="form.maxPeoplePerBooking" :min="1" :max="form.capacity" />
          </div>
        </el-form-item>
        <el-form-item label="封面图片">
          <div style="display:flex;gap:12px;align-items:center"><el-input v-model="form.coverUrl" placeholder="上传后自动填入 URL" clearable /><label class="el-button el-button--default"><span>上传图片</span><input type="file" accept="image/jpeg,image/png,image/webp" style="display:none" @change="uploadCover" /></label></div>
        </el-form-item>
        <el-form-item label="场地说明"><el-input v-model="form.description" type="textarea" rows="3" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="dialog=false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存</el-button></template>
    </el-dialog>

    <el-dialog v-model="managerDialog" title="分配场地负责人" width="520px">
      <el-select v-model="selectedManagers" multiple filterable placeholder="选择启用的用户账号" style="width:100%">
        <el-option v-for="u in users" :key="u.id" :label="`${u.name}（${u.account}）`" :value="u.id" />
      </el-select>
      <p class="muted">保存后新负责人自动获得 VENUE_ADMIN 角色，移除且不再负责其他场地者会回收该角色。</p>
      <template #footer><el-button @click="managerDialog=false">取消</el-button><el-button type="primary" @click="saveManagers">保存负责人</el-button></template>
    </el-dialog>
  </PageContainer>
</template>
<script setup lang="ts">
import { onMounted, reactive, ref } from "vue";
import { ElMessage, PageContainer, StatusTag, confirmAction, useAuthStore } from "@/shared";
import type { UserAdminVO, VenueAdminVO, VenueUpsert } from "@/shared";
import { adminApi } from "../api";

const auth = useAuthStore();
const items = ref<VenueAdminVO[]>([]); const loading = ref(false); const error = ref<string | null>(null);
const dialog = ref(false); const saving = ref(false);
const form = reactive({ id: "", name: "", type: "研讨室", location: "", capacity: 20, description: "", coverUrl: null as string | null, imageUrls: [] as string[], openTime: "08:00:00", closeTime: "22:00:00", maxAdvanceDays: 14, cancelBeforeMinutes: 60, maxPeoplePerBooking: 20, version: 0 });
const managerDialog = ref(false); const currentManagerVenue = ref<VenueAdminVO | null>(null); const selectedManagers = ref<string[]>([]); const users = ref<UserAdminVO[]>([]);

async function load() {
  loading.value = true; error.value = null;
  try { items.value = (await adminApi.venues({ page: 1, pageSize: 100 })).items; }
  catch (e) { error.value = e instanceof Error ? e.message : "加载失败"; }
  finally { loading.value = false; }
}
function fillForm(v?: VenueAdminVO) {
  Object.assign(form, v ? { id: v.id, name: v.name, type: v.type, location: v.location, capacity: v.capacity, description: v.description, coverUrl: v.coverUrl, imageUrls: [...v.imageUrls], openTime: v.openTime, closeTime: v.closeTime, maxAdvanceDays: v.rules.maxAdvanceDays, cancelBeforeMinutes: v.rules.cancelBeforeMinutes, maxPeoplePerBooking: v.rules.maxPeoplePerBooking, version: v.version } : { id: "", name: "", type: "研讨室", location: "", capacity: 20, description: "", coverUrl: null, imageUrls: [], openTime: "08:00:00", closeTime: "22:00:00", maxAdvanceDays: 14, cancelBeforeMinutes: 60, maxPeoplePerBooking: 20, version: 0 });
  dialog.value = true;
}
const openCreate = () => fillForm();
const openEdit = (v: VenueAdminVO) => fillForm(v);
function payload(): VenueUpsert {
  const base: VenueUpsert = { name: form.name, type: form.type, location: form.location, capacity: form.capacity, description: form.description, coverUrl: form.coverUrl, imageUrls: form.imageUrls, openTime: form.openTime, closeTime: form.closeTime, rules: { maxAdvanceDays: form.maxAdvanceDays, cancelBeforeMinutes: form.cancelBeforeMinutes, maxPeoplePerBooking: form.maxPeoplePerBooking } };
  return form.id ? { ...base, version: form.version } : base;
}
async function save() {
  if (!form.name.trim() || !form.location.trim()) { ElMessage.warning("请填写场地名称与位置"); return; }
  saving.value = true;
  try { if (form.id) await adminApi.updateVenue(form.id, payload()); else await adminApi.createVenue(payload()); dialog.value = false; ElMessage.success("保存成功"); await load(); }
  finally { saving.value = false; }
}
async function changeStatus(v: VenueAdminVO, status: string) {
  if (!(await confirmAction({ title: "修改场地状态", message: `确认将「${v.name}」状态改为 ${status}？若有未来有效预约，关闭会被后端拒绝。` }))) return;
  await adminApi.venueStatus(v.id, status, v.version); ElMessage.success("状态已更新"); await load();
}
async function uploadCover(e: Event) {
  const input = e.target as HTMLInputElement; const file = input.files?.[0]; if (!file) return;
  try { const r = await adminApi.uploadImage(file); form.coverUrl = r.url; ElMessage.success("图片已上传"); }
  finally { input.value = ""; }
}
async function openManagers(v: VenueAdminVO) {
  currentManagerVenue.value = v; selectedManagers.value = [...v.managerIds];
  users.value = (await adminApi.users({ page: 1, pageSize: 100, status: "ACTIVE" })).items; managerDialog.value = true;
}
async function saveManagers() {
  if (!currentManagerVenue.value) return;
  const latest = await adminApi.venue(currentManagerVenue.value.id);
  await adminApi.setManagers(latest.id, selectedManagers.value, latest.version); managerDialog.value = false; ElMessage.success("负责人已更新"); await load();
}
onMounted(load);
</script>

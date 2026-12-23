<template>
  <PageContainer title="时段管理" subtitle="按具体使用日期维护可预约时段；容量修改不得小于已占人数" :loading="loading" :error="error" @retry="loadSlots">
    <template #actions><el-button type="primary" :disabled="!venueId" @click="batchDialog = true">批量生成时段</el-button></template>
    <div class="toolbar">
      <el-select v-model="venueId" placeholder="选择场地" style="width:280px" @change="loadSlots"><el-option v-for="v in venues" :key="v.id" :label="v.name" :value="v.id" /></el-select>
      <el-date-picker v-model="range" type="daterange" value-format="YYYY-MM-DD" :clearable="false" @change="loadSlots" />
      <el-button @click="loadSlots">查询</el-button>
    </div>
    <el-table :data="slots" border stripe>
      <el-table-column prop="bookingDate" label="日期" width="130" /><el-table-column label="时段" width="210"><template #default="{ row }">{{ row.startTime }} - {{ row.endTime }}</template></el-table-column>
      <el-table-column label="占用 / 容量" width="150"><template #default="{ row }">{{ row.reservedCount }} / {{ row.capacity }}（余 {{ row.remaining }}）</template></el-table-column>
      <el-table-column label="状态" width="110"><template #default="{ row }"><StatusTag kind="slot" :value="row.status" /></template></el-table-column>
      <el-table-column label="操作" width="220"><template #default="{ row }">
        <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
        <el-button v-if="row.status === 'OPEN'" link type="danger" @click="toggle(row, 'CLOSED')">关闭</el-button>
        <el-button v-else link type="success" @click="toggle(row, 'OPEN')">开放</el-button>
      </template></el-table-column>
    </el-table>
    <EmptyState v-if="!slots.length" description="该日期范围暂无时段，可点击右上角批量生成" />

    <el-dialog v-model="batchDialog" title="批量生成具体日期时段" width="660px">
      <el-form label-width="110px">
        <el-form-item label="日期范围"><el-date-picker v-model="batchRange" type="daterange" value-format="YYYY-MM-DD" :clearable="false" style="width:100%" /></el-form-item>
        <el-form-item label="星期"><el-checkbox-group v-model="batch.daysOfWeek"><el-checkbox v-for="d in days" :key="d.v" :value="d.v">{{ d.label }}</el-checkbox></el-checkbox-group></el-form-item>
        <el-form-item label="时间窗口">
          <div v-for="(w, idx) in batch.windows" :key="idx" style="display:flex;gap:8px;align-items:center;margin-bottom:8px;width:100%">
            <el-input v-model="w.startTime" style="width:110px" placeholder="08:00:00" /><span>-</span><el-input v-model="w.endTime" style="width:110px" placeholder="10:00:00" />
            <span>容量</span><el-input-number v-model="w.capacity" :min="1" /><el-button link type="danger" @click="batch.windows.splice(idx,1)">删除</el-button>
          </div>
          <el-button size="small" @click="batch.windows.push({ startTime: '14:00:00', endTime: '16:00:00', capacity: 20 })">添加窗口</el-button>
        </el-form-item>
      </el-form>
      <template #footer><el-button @click="batchDialog=false">取消</el-button><el-button type="primary" :loading="saving" @click="submitBatch">生成</el-button></template>
    </el-dialog>

    <el-dialog v-model="editDialog" title="修改时段" width="460px">
      <el-form label-width="90px"><el-form-item label="开始时间"><el-input v-model="editForm.startTime" /></el-form-item><el-form-item label="结束时间"><el-input v-model="editForm.endTime" /></el-form-item><el-form-item label="容量"><el-input-number v-model="editForm.capacity" :min="1" /></el-form-item></el-form>
      <template #footer><el-button @click="editDialog=false">取消</el-button><el-button type="primary" @click="saveEdit">保存</el-button></template>
    </el-dialog>
  </PageContainer>
</template>
<script setup lang="ts">
import { onMounted, reactive, ref } from "vue";
import { ElMessage, PageContainer, StatusTag, EmptyState, confirmAction } from "@/shared";
import type { SlotAdminVO, VenueAdminVO } from "@/shared";
import { adminApi } from "../api";

function dateStr(offset: number) { const d = new Date(); d.setDate(d.getDate() + offset); const p = (n: number) => String(n).padStart(2, "0"); return `${d.getFullYear()}-${p(d.getMonth()+1)}-${p(d.getDate())}`; }
const days = [{ v: 1, label: "周一" }, { v: 2, label: "周二" }, { v: 3, label: "周三" }, { v: 4, label: "周四" }, { v: 5, label: "周五" }, { v: 6, label: "周六" }, { v: 7, label: "周日" }];
const venues = ref<VenueAdminVO[]>([]); const venueId = ref(""); const range = ref<string[]>([dateStr(0), dateStr(6)]);
const slots = ref<SlotAdminVO[]>([]); const loading = ref(false); const error = ref<string | null>(null); const saving = ref(false);
const batchDialog = ref(false); const batchRange = ref<string[]>([dateStr(1), dateStr(7)]);
const batch = reactive({ daysOfWeek: [1, 2, 3, 4, 5] as number[], windows: [{ startTime: "08:00:00", endTime: "10:00:00", capacity: 20 }] });
const editDialog = ref(false); const editForm = reactive({ id: "", startTime: "", endTime: "", capacity: 1, version: 0 });

async function loadSlots() {
  if (!venueId.value) return;
  loading.value = true; error.value = null;
  try { slots.value = await adminApi.slots(venueId.value, range.value[0], range.value[1]); }
  catch (e) { error.value = e instanceof Error ? e.message : "加载失败"; }
  finally { loading.value = false; }
}
async function init() { venues.value = (await adminApi.venues({ page: 1, pageSize: 100 })).items; if (venues.value.length) { venueId.value = venues.value[0].id; await loadSlots(); } }
async function submitBatch() {
  saving.value = true;
  try {
    const r = await adminApi.batchSlots({ venueId: venueId.value, startDate: batchRange.value[0], endDate: batchRange.value[1], daysOfWeek: batch.daysOfWeek, windows: batch.windows });
    batchDialog.value = false; ElMessage.success(`新增 ${r.createdCount} 个时段，跳过重复 ${r.skippedCount} 个`); await loadSlots();
  } finally { saving.value = false; }
}
function openEdit(row: SlotAdminVO) { Object.assign(editForm, { id: row.id, startTime: row.startTime, endTime: row.endTime, capacity: row.capacity, version: row.version }); editDialog.value = true; }
async function saveEdit() { await adminApi.updateSlot(editForm.id, { startTime: editForm.startTime, endTime: editForm.endTime, capacity: editForm.capacity, version: editForm.version }); editDialog.value = false; ElMessage.success("已保存"); await loadSlots(); }
async function toggle(row: SlotAdminVO, st: "OPEN" | "CLOSED") {
  if (!(await confirmAction({ title: "切换时段状态", message: `确认将该时段设为 ${st}？存在有效预约时关闭会被拒绝。` }))) return;
  await adminApi.slotStatus(row.id, st, row.version); ElMessage.success("已更新"); await loadSlots();
}
onMounted(init);
</script>

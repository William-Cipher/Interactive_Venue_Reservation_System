<template>
  <PageContainer title="预约审核管理" subtitle="审核操作携带 version 乐观锁；驳回与强制取消必须填写原因" :loading="loading" :error="error" @retry="load">
    <div class="toolbar">
      <el-select v-model="status" placeholder="全部状态" clearable style="width:160px" @change="load"><el-option v-for="s in statuses" :key="s" :label="statusMeta('reservation', s).label" :value="s" /></el-select>
      <el-date-picker v-model="bookingDate" type="date" value-format="YYYY-MM-DD" placeholder="使用日期" clearable @change="load" />
      <el-button type="primary" @click="load">查询</el-button>
    </div>
    <el-table :data="items" border stripe>
      <el-table-column label="申请人" width="160"><template #default="{ row }">{{ row.applicant.name }}（{{ row.applicant.campusId }}）</template></el-table-column>
      <el-table-column prop="venueName" label="场地" min-width="150" />
      <el-table-column label="日期 / 时段" width="235"><template #default="{ row }">{{ row.bookingDate }} {{ row.startTime.slice(0,5) }}~{{ row.endTime.slice(0,5) }}</template></el-table-column>
      <el-table-column prop="peopleCount" label="人数" width="70" />
      <el-table-column label="状态" width="110"><template #default="{ row }"><StatusTag kind="reservation" :value="row.status" /></template></el-table-column>
      <el-table-column label="操作" width="290"><template #default="{ row }">
        <el-button link @click="showDetail(row.id)">详情</el-button>
        <el-button v-if="row.status === 'PENDING'" link type="success" @click="openAction('approve', row.id, row.version)">通过</el-button>
        <el-button v-if="row.status === 'PENDING'" link type="danger" @click="openAction('reject', row.id, row.version)">拒绝</el-button>
        <el-button v-if="row.status === 'PENDING' || row.status === 'APPROVED'" link type="warning" @click="openAction('cancel', row.id, row.version)">强制取消</el-button>
      </template></el-table-column>
    </el-table>
    <EmptyState v-if="!items.length" description="没有符合条件的预约" />

    <el-dialog v-model="actionDialog" :title="actionTitle" width="440px">
      <el-input v-model="reason" type="textarea" rows="4" :placeholder="actionMode === 'approve' ? '审核备注（可选）' : '请填写原因（必填）'" />
      <template #footer><el-button @click="actionDialog=false">取消</el-button><el-button type="primary" :loading="acting" @click="submitAction">确认提交</el-button></template>
    </el-dialog>

    <el-dialog v-model="detailDialog" title="预约与审批记录" width="680px">
      <template v-if="detail">
        <p><strong>{{ detail.venueName }}</strong> · {{ detail.applicant.name }} · {{ detail.purpose }}</p>
        <el-timeline><el-timeline-item v-for="(l, i) in detail.approvalLogs" :key="i" :timestamp="l.createdAt">{{ l.operatorName }}：{{ l.fromStatus || '创建' }} → {{ l.toStatus }}（{{ l.comment || '无备注' }}）</el-timeline-item></el-timeline>
      </template>
    </el-dialog>
  </PageContainer>
</template>
<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { ElMessage, PageContainer, StatusTag, EmptyState, statusMeta } from "@/shared";
import type { ReservationAdminSummary, ReservationAdminDetail } from "@/shared";
import { adminApi } from "../api";

const statuses = ["PENDING", "APPROVED", "CHECKED_IN", "COMPLETED", "REJECTED", "CANCELLED", "EXPIRED"];
const items = ref<ReservationAdminSummary[]>([]); const status = ref("PENDING"); const bookingDate = ref<string>();
const loading = ref(false); const error = ref<string | null>(null);
const actionDialog = ref(false); const acting = ref(false); const actionMode = ref<"approve" | "reject" | "cancel">("approve"); const targetId = ref(""); const targetVersion = ref(0); const reason = ref("");
const detailDialog = ref(false); const detail = ref<ReservationAdminDetail | null>(null);
const actionTitles: Record<typeof actionMode.value, string> = { approve: "审核通过", reject: "审核拒绝", cancel: "管理员强制取消" };
const actionTitle = computed(() => actionTitles[actionMode.value]);

async function load() {
  loading.value = true; error.value = null;
  try { items.value = (await adminApi.reservations({ status: status.value || undefined, bookingDate: bookingDate.value || undefined, page: 1, pageSize: 100 })).items; }
  catch (e) { error.value = e instanceof Error ? e.message : "加载失败"; }
  finally { loading.value = false; }
}
function openAction(mode: "approve" | "reject" | "cancel", id: string, version: number) { actionMode.value = mode; targetId.value = id; targetVersion.value = version; reason.value = ""; actionDialog.value = true; }
async function submitAction() {
  if (actionMode.value !== "approve" && !reason.value.trim()) { ElMessage.warning("请填写原因"); return; }
  acting.value = true;
  try {
    if (actionMode.value === "approve") await adminApi.approve(targetId.value, targetVersion.value, reason.value.trim() || undefined);
    else if (actionMode.value === "reject") await adminApi.reject(targetId.value, targetVersion.value, reason.value.trim());
    else await adminApi.forceCancel(targetId.value, targetVersion.value, reason.value.trim());
    actionDialog.value = false; ElMessage.success("操作成功"); await load();
  } finally { acting.value = false; }
}
async function showDetail(id: string) { detail.value = await adminApi.reservation(id); detailDialog.value = true; }
onMounted(load);
</script>

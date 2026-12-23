<template>
  <PageContainer title="我的预约" subtitle="查看审核进度、取消预约或进入签到与评价" :loading="loading" :error="error" @retry="load">
    <div class="toolbar">
      <el-select v-model="status" placeholder="全部状态" clearable style="width:180px" @change="search">
        <el-option v-for="s in statuses" :key="s" :label="statusMeta('reservation', s).label" :value="s" />
      </el-select>
      <el-button type="primary" @click="$router.push('/')">去预约新场地</el-button>
    </div>
    <el-table v-if="items.length" :data="items" border stripe>
      <el-table-column prop="venueName" label="场地" min-width="180" />
      <el-table-column label="日期与时段" width="250"><template #default="{ row }">{{ row.bookingDate }} {{ row.startTime }}~{{ row.endTime }}</template></el-table-column>
      <el-table-column prop="peopleCount" label="人数" width="80" />
      <el-table-column label="状态" width="110"><template #default="{ row }"><StatusTag kind="reservation" :value="row.status" /></template></el-table-column>
      <el-table-column label="操作" width="200"><template #default="{ row }">
        <el-button link type="primary" @click="$router.push(`/reservations/${row.id}`)">详情</el-button>
        <el-button v-if="row.status === 'PENDING' || row.status === 'APPROVED'" link type="danger" @click="cancel(row.id, row.version)">取消</el-button>
      </template></el-table-column>
    </el-table>
    <EmptyState v-else description="暂无相关预约记录" />
    <div class="pagination-bar"><el-pagination background layout="total, prev, pager, next" :total="total" :page-size="10" :current-page="page" @current-change="onPage" /></div>
  </PageContainer>
</template>
<script setup lang="ts">
import { onMounted, ref } from "vue";
import { ElMessage, PageContainer, StatusTag, EmptyState, statusMeta, confirmAction, ApiError } from "@/shared";
import type { ReservationSummary, ReservationStatus } from "@/shared";
import { portalApi } from "../api";

const items = ref<ReservationSummary[]>([]);
const statuses: ReservationStatus[] = portalApi.statuses();
const total = ref(0); const page = ref(1); const status = ref<string>();
const loading = ref(false); const error = ref<string | null>(null);

async function load() {
  loading.value = true; error.value = null;
  try { const d = await portalApi.myReservations(status.value, page.value, 10); items.value = d.items; total.value = d.total; }
  catch (e) { error.value = e instanceof Error ? e.message : "加载失败"; }
  finally { loading.value = false; }
}
function search() { page.value = 1; load(); }
function onPage(p: number) { page.value = p; load(); }
async function cancel(id: string, version: number) {
  if (!(await confirmAction({ title: "取消预约", message: "确认取消该预约吗？取消后将释放名额。" }))) return;
  try { await portalApi.cancel(id, version); ElMessage.success("已取消"); await load(); }
  catch (e) { if (e instanceof ApiError && (e.code === "VERSION_CONFLICT" || e.code === "RESERVATION_STATE_INVALID")) await load(); }
}
onMounted(load);
</script>

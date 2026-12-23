<template>
  <PageContainer title="预约详情" subtitle="审核、取消、签到与评价状态以服务端返回为准" :loading="loading" :error="error" @retry="load">
    <template #actions><el-button @click="$router.push('/reservations')">返回我的预约</el-button></template>
    <template v-if="detail">
      <el-card>
        <div class="row-between">
          <h3 style="margin:0">{{ detail.venueName }}</h3>
          <StatusTag kind="reservation" :value="detail.status" />
        </div>
        <el-descriptions :column="2" border style="margin-top:18px">
          <el-descriptions-item label="位置">{{ detail.venueLocation }}</el-descriptions-item>
          <el-descriptions-item label="预约编号">{{ detail.id }}</el-descriptions-item>
          <el-descriptions-item label="使用日期">{{ detail.bookingDate }}</el-descriptions-item>
          <el-descriptions-item label="时段">{{ detail.startTime }} - {{ detail.endTime }}</el-descriptions-item>
          <el-descriptions-item label="人数">{{ detail.peopleCount }} 人</el-descriptions-item>
          <el-descriptions-item label="提交时间">{{ detail.createdAt }}</el-descriptions-item>
          <el-descriptions-item label="用途" :span="2">{{ detail.purpose }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.rejectReason" label="驳回原因" :span="2">{{ detail.rejectReason }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.cancelReason" label="取消原因" :span="2">{{ detail.cancelReason }}</el-descriptions-item>
        </el-descriptions>
        <div style="margin-top:20px;display:flex;gap:12px">
          <el-button v-if="detail.allowedActions.includes('CANCEL')" type="danger" plain @click="cancel">取消预约</el-button>
          <el-button v-if="detail.allowedActions.includes('CREATE_REVIEW')" type="primary" @click="reviewDialog = true">评价本次使用</el-button>
        </div>
      </el-card>

      <el-card v-if="ticket" style="margin-top:20px">
        <template #header><strong>签到二维码</strong></template>
        <div class="qr-box">
          <img v-if="qrUrl" :src="qrUrl" alt="签到二维码" style="width:200px;height:200px" />
          <div>
            <el-tag :type="ticket.checkinStatus === 'READY' ? 'success' : 'info'">{{ ticketLabel }}</el-tag>
            <p>{{ ticket.reason || (ticket.qrPayload ? "请出示给场地管理员扫码或核对预约编号" : "") }}</p>
            <p class="muted">签到窗口：{{ ticket.windowStart }} 至 {{ ticket.windowEnd }}</p>
          </div>
        </div>
      </el-card>
    </template>

    <el-dialog v-model="reviewDialog" title="评价场地使用体验" width="480px">
      <el-form label-position="top">
        <el-form-item label="评分"><el-rate v-model="reviewForm.rating" :max="5" /></el-form-item>
        <el-form-item label="文字评价"><el-input v-model="reviewForm.content" type="textarea" maxlength="500" show-word-limit rows="4" /></el-form-item>
        <el-form-item><el-checkbox v-model="reviewForm.anonymous">匿名展示</el-checkbox></el-form-item>
      </el-form>
      <template #footer><el-button @click="reviewDialog=false">取消</el-button><el-button type="primary" :loading="reviewing" @click="submitReview">提交评价</el-button></template>
    </el-dialog>
  </PageContainer>
</template>
<script setup lang="ts">
import { computed, onMounted, reactive, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import QRCode from "qrcode";
import { ElMessage, PageContainer, StatusTag, confirmAction, ApiError } from "@/shared";
import type { ReservationDetail, CheckinTicketVO } from "@/shared";
import { portalApi } from "../api";

const route = useRoute(); const router = useRouter();
const id = String(route.params.id);
const detail = ref<ReservationDetail | null>(null);
const ticket = ref<CheckinTicketVO | null>(null);
const qrUrl = ref("");
const loading = ref(false); const error = ref<string | null>(null);
const reviewDialog = ref(false); const reviewing = ref(false);
const reviewForm = reactive({ rating: 5, content: "", anonymous: false });
const ticketLabel = computed(() => ticket.value ? ({ READY: "当前可签到", CHECKED_IN: "已完成签到", NOT_OPEN: "签到未开放", UNAVAILABLE: "当前不可签到" }[ticket.value.checkinStatus] || ticket.value.checkinStatus) : "");

async function load() {
  loading.value = true; error.value = null;
  try {
    detail.value = await portalApi.reservation(id);
    ticket.value = await portalApi.ticket(id);
    qrUrl.value = ticket.value.qrPayload ? await QRCode.toDataURL(ticket.value.qrPayload, { width: 220, margin: 1 }) : "";
  } catch (e) { error.value = e instanceof Error ? e.message : "加载失败"; }
  finally { loading.value = false; }
}
async function cancel() {
  if (!detail.value || !(await confirmAction({ title: "取消预约", message: "确认取消该预约吗？" }))) return;
  try { await portalApi.cancel(id, detail.value.version); ElMessage.success("已取消"); await load(); }
  catch (e) { if (e instanceof ApiError && e.code === "VERSION_CONFLICT") await load(); }
}
async function submitReview() {
  reviewing.value = true;
  try { await portalApi.createReview({ reservationId: id, ...reviewForm }); reviewDialog.value = false; ElMessage.success("感谢你的评价"); await load(); }
  catch (e) { if (e instanceof ApiError && e.code === "REVIEW_ALREADY_EXISTS") { reviewDialog.value = false; await load(); } }
  finally { reviewing.value = false; }
}
onMounted(load);
</script>

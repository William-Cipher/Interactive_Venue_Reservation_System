<template>
  <PageContainer title="签到核验" subtitle="支持粘贴二维码 JSON、扫描枪输入或手工输入预约编号；先预览核对再确认">
    <el-card style="max-width:860px">
      <div style="display:flex;gap:12px"><el-input v-model="input" size="large" placeholder='输入预约 ID 或粘贴 {"v":1,"reservationId":"123"}' clearable @keyup.enter="preview" /><el-button type="primary" size="large" :loading="loading" @click="preview">查询预览</el-button></div>
      <el-alert v-if="error" :title="error" type="error" show-icon style="margin-top:16px" :closable="false" />
      <template v-if="data">
        <el-divider />
        <h3>{{ data.applicant.name }}（{{ data.applicant.campusId }} / {{ data.applicant.account }}）</h3>
        <p>场地：{{ data.reservation.venueName }}（{{ data.reservation.venueLocation }}）｜人数：{{ data.reservation.peopleCount }}</p>
        <p>使用日期：{{ data.reservation.bookingDate }} {{ data.reservation.startTime }} - {{ data.reservation.endTime }}｜状态：{{ data.reservation.status }}</p>
        <p class="muted">签到窗口：{{ data.windowStart }} 至 {{ data.windowEnd }}</p>
        <el-alert v-if="data.reason" :title="data.reason" :type="data.canConfirm ? 'warning' : 'info'" show-icon :closable="false" />
        <el-button type="success" size="large" style="margin-top:18px" :disabled="!data.canConfirm" :loading="confirming" @click="confirm">确认签到</el-button>
      </template>
      <el-result v-if="done" icon="success" title="签到已完成" :sub-title="done" />
    </el-card>
  </PageContainer>
</template>
<script setup lang="ts">
import { ref } from "vue";
import { ElMessage, PageContainer, ApiError } from "@/shared";
import type { CheckinPreviewVO } from "@/shared";
import { adminApi } from "../api";

const input = ref(""); const data = ref<CheckinPreviewVO | null>(null); const error = ref(""); const done = ref(""); const loading = ref(false); const confirming = ref(false);
function parseInput(): string | null {
  const text = input.value.trim(); if (!text) return null;
  if (text.startsWith("{")) {
    try { const obj = JSON.parse(text) as { v?: number; reservationId?: string }; return obj.v === 1 && obj.reservationId ? String(obj.reservationId) : null; } catch { return null; }
  }
  return /^\d+$/.test(text) ? text : null;
}
async function preview() {
  error.value = ""; done.value = ""; data.value = null;
  const id = parseInput(); if (!id) { error.value = "无法识别输入，请输入数字预约 ID 或合法二维码 JSON"; return; }
  loading.value = true;
  try { data.value = await adminApi.checkinPreview(id); } catch (e) { error.value = e instanceof Error ? e.message : "查询失败"; }
  finally { loading.value = false; }
}
async function confirm() {
  if (!data.value) return; confirming.value = true; error.value = "";
  try { const r = await adminApi.checkinConfirm(data.value.reservation.id, data.value.version); done.value = `${r.reservation.venueName} · ${r.reservation.bookingDate}，签到时间 ${r.checkedInAt}`; data.value = null; }
  catch (e) { if (e instanceof ApiError) { error.value = e.message; await preview(); } }
  finally { confirming.value = false; }
}
</script>

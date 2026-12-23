<template>
  <PageContainer :title="venue?.name || '场地详情'" subtitle="选择日期与可用时段提交预约申请" :loading="loading" :error="error" @retry="init">
    <template #actions><el-button @click="$router.push('/')">返回场地列表</el-button></template>
    <template v-if="venue">
      <el-row :gutter="20">
        <el-col :span="9">
          <el-card>
            <div class="venue-cover" style="height:230px"><img v-if="venue.coverUrl" :src="venue.coverUrl" alt="场地封面" /><span v-else>{{ venue.type }}</span></div>
            <div class="row-between"><StatusTag kind="venue" :value="venue.status" /><span>评分 {{ venue.ratingSummary.avgRating.toFixed(1) }}（{{ venue.ratingSummary.reviewCount }}）</span></div>
            <p>位置：{{ venue.location }} ｜ 容量：{{ venue.capacity }} 人</p>
            <p>开放时间：{{ venue.openTime }} - {{ venue.closeTime }}</p>
            <p class="muted">最多提前 {{ venue.rules.maxAdvanceDays }} 天预约；开课前 {{ venue.rules.cancelBeforeMinutes }} 分钟前可自助取消；单次最多 {{ venue.rules.maxPeoplePerBooking }} 人。</p>
            <p>{{ venue.description }}</p>
            <ImagePreview v-if="venue.imageUrls.length" :urls="venue.imageUrls" />
          </el-card>
        </el-col>
        <el-col :span="15">
          <el-card>
            <div class="row-between">
              <h3 style="margin:0">选择使用日期</h3>
              <el-date-picker v-model="selectedDate" type="date" value-format="YYYY-MM-DD" :clearable="false" :disabled-date="disabledDate" @change="loadSlots" />
            </div>
            <div v-if="slots.length" class="slot-grid">
              <el-card v-for="s in slots" :key="s.slotId" shadow="never">
                <div class="row-between"><strong>{{ s.startTime }} - {{ s.endTime }}</strong><StatusTag kind="slot" :value="s.status" /></div>
                <p class="muted">剩余 {{ s.remaining }} / {{ s.capacity }} 人 · 单次最多 {{ s.maxBookablePeople }} 人</p>
                <el-button type="primary" style="width:100%" :disabled="s.status !== 'AVAILABLE' || venue.status !== 'OPEN'" @click="openReserve(s)">选择预约</el-button>
              </el-card>
            </div>
            <EmptyState v-else description="当日暂无已排期时段，请选择其他日期" />
          </el-card>
        </el-col>
      </el-row>

      <el-card style="margin-top:20px">
        <template #header><strong>场地评价（{{ reviewTotal }}）</strong></template>
        <div v-for="r in reviews" :key="r.id" style="padding:12px 0;border-bottom:1px solid #eef2f7">
          <div class="row-between"><span><strong>{{ r.authorName }}</strong> · 评分 {{ r.rating }} / 5</span><span class="muted">{{ r.createdAt }}</span></div>
          <p style="margin:8px 0 0">{{ r.content || "用户未填写文字评价" }}</p>
        </div>
        <EmptyState v-if="!reviews.length" description="暂无公开评价" />
        <div class="pagination-bar"><el-pagination background layout="prev, pager, next" :total="reviewTotal" :page-size="10" @current-change="loadReviews" /></div>
      </el-card>
    </template>

    <el-dialog v-model="dialog" title="确认预约信息" width="480px" :close-on-click-modal="!submitting">
      <el-form label-position="top">
        <el-form-item label="预约时段"><el-input :model-value="selectedSlot ? `${selectedDate} ${selectedSlot.startTime}-${selectedSlot.endTime}` : ''" disabled /></el-form-item>
        <el-form-item label="使用用途" required><el-input v-model="form.purpose" type="textarea" maxlength="200" show-word-limit placeholder="例如：课程小组研讨、社团活动排练" /></el-form-item>
        <el-form-item label="预约人数"><el-input-number v-model="form.peopleCount" :min="1" :max="selectedSlot?.maxBookablePeople || 1" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="dialog=false" :disabled="submitting">取消</el-button><el-button type="primary" :loading="submitting" @click="submitReservation">提交预约</el-button></template>
    </el-dialog>
  </PageContainer>
</template>
<script setup lang="ts">
import { onMounted, reactive, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import { ElMessage, PageContainer, StatusTag, EmptyState, ImagePreview, ApiError, confirmAction } from "@/shared";
import type { SlotAvailability, VenueDetail } from "@/shared";
import { portalApi } from "../api";

const route = useRoute();
const router = useRouter();
const venueId = String(route.params.id);
function todayStr() { const d = new Date(); d.setMinutes(d.getMinutes() - d.getTimezoneOffset()); return d.toISOString().slice(0, 10); }

const venue = ref<VenueDetail | null>(null);
const slots = ref<SlotAvailability[]>([]);
const reviews = ref<Awaited<ReturnType<typeof portalApi.reviews>>["items"]>([]);
const reviewTotal = ref(0);
const loading = ref(false);
const error = ref<string | null>(null);
const selectedDate = ref(todayStr());

async function loadSlots() {
  if (!selectedDate.value) return;
  try { slots.value = (await portalApi.slots(venueId, selectedDate.value)).items; }
  catch (e) { ElMessage.error(e instanceof Error ? e.message : "时段加载失败"); }
}
async function loadReviews(page = 1) {
  const data = await portalApi.reviews(venueId, page);
  reviews.value = data.items; reviewTotal.value = data.total;
}
async function init() {
  loading.value = true; error.value = null;
  try { venue.value = await portalApi.venue(venueId); await Promise.all([loadSlots(), loadReviews(1)]); }
  catch (e) { error.value = e instanceof Error ? e.message : "加载失败"; }
  finally { loading.value = false; }
}
function disabledDate(d: Date) {
  const now = new Date(); now.setHours(0, 0, 0, 0);
  const maxDays = venue.value?.rules.maxAdvanceDays ?? 14;
  const max = new Date(now); max.setDate(max.getDate() + maxDays);
  return d.getTime() < now.getTime() || d.getTime() > max.getTime();
}

const dialog = ref(false);
const submitting = ref(false);
const selectedSlot = ref<SlotAvailability | null>(null);
const draftKey = ref(crypto.randomUUID());
const form = reactive({ purpose: "", peopleCount: 1 });

function openReserve(s: SlotAvailability) {
  selectedSlot.value = s; form.purpose = ""; form.peopleCount = Math.min(2, s.maxBookablePeople || 1);
  draftKey.value = crypto.randomUUID(); dialog.value = true;
}

async function submitReservation() {
  if (!selectedSlot.value || !venue.value) return;
  if (!form.purpose.trim()) { ElMessage.warning("请填写使用用途"); return; }
  submitting.value = true;
  try {
    const created = await portalApi.createReservation({
      venueId: venue.value.id, slotId: selectedSlot.value.slotId, bookingDate: selectedDate.value,
      purpose: form.purpose.trim(), peopleCount: form.peopleCount
    }, draftKey.value);
    dialog.value = false; ElMessage.success("预约已提交，等待审核");
    router.push(`/reservations/${created.id}`);
  } catch (e) {
    if (e instanceof ApiError && e.code === "DUPLICATE_ACTIVE_RESERVATION") {
      if (await confirmAction({ title: "你已有该时段的有效预约", message: "同一时段已有待审核或已通过的预约，是否前往“我的预约”查看？", confirmText: "查看我的预约" })) { dialog.value = false; router.push("/reservations"); }
    }
    else if (e instanceof ApiError && e.code === "SLOT_FULL") { ElMessage.warning("手慢了，该时段余量已变化，已为你刷新"); await loadSlots(); }
    else if (e instanceof ApiError && (e.code === "SLOT_UNAVAILABLE" || e.code === "IDEMPOTENCY_KEY_REUSED")) { draftKey.value = crypto.randomUUID(); await loadSlots(); ElMessage.error(e.message); }
    else ElMessage.error(e instanceof Error ? e.message : "提交失败，可稍后重试");
  } finally { submitting.value = false; }
}
onMounted(init);
</script>

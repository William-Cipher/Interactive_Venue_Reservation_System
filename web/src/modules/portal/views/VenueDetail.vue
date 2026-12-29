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
              <el-date-picker v-model="selectedDate" type="date" value-format="YYYY-MM-DD" :clearable="false" :disabled-date="disabledDate" @change="onDateChange" />
            </div>
            <div v-if="slots.length" class="slot-grid">
              <el-card v-for="s in slots" :key="s.slotId" shadow="never">
                <div class="row-between"><strong>{{ s.startTime }} - {{ s.endTime }}</strong><StatusTag kind="slot" :value="s.status" /></div>
                <p class="muted">剩余 {{ s.remaining }} / {{ s.capacity }} 人 · 单次最多 {{ s.maxBookablePeople }} 人</p>
                <div v-if="(s.openPairingCount || 0) > 0" style="margin:-4px 0 8px">
                  <el-tag size="small" type="warning" effect="plain">有 {{ s.openPairingCount }} 个拼场招募可加入</el-tag>
                </div>
                <div v-if="(s.waitingCount || 0) > 0" style="margin:-4px 0 8px">
                  <el-tag v-if="s.myWaitlistId" size="small" type="danger" effect="plain">候补排队中 · 第 {{ s.myWaitlistPosition }} 位 / 共 {{ s.waitingCount }} 人</el-tag>
                  <el-tag v-else size="small" type="info" effect="plain">已有 {{ s.waitingCount }} 人候补</el-tag>
                </div>
                <template v-if="s.status === 'FULL' && venue.status === 'OPEN'">
                  <el-button v-if="s.myWaitlistId" type="warning" plain style="width:100%" :loading="waitlistBusyId === s.myWaitlistId" @click="leaveWaitlist(s)">取消候补</el-button>
                  <el-button v-else type="warning" plain style="width:100%" @click="openWaitlist(s)">{{ (s.waitingCount || 0) > 0 ? `加入候补 · 已有 ${s.waitingCount} 人排队` : "加入候补" }}</el-button>
                </template>
                <el-button v-else type="primary" style="width:100%" :disabled="s.status !== 'AVAILABLE' || venue.status !== 'OPEN'" @click="openReserve(s)">选择预约</el-button>
              </el-card>
            </div>
            <EmptyState v-else description="当日暂无已排期时段，请选择其他日期" />
          </el-card>
        </el-col>
      </el-row>

      <el-card style="margin-top:20px" class="pairing-section">
        <template #header>
          <div class="row-between" style="flex-wrap:wrap;gap:8px">
            <strong>临时拼场 · 寻找球友（{{ selectedDate }}）</strong>
            <div style="display:flex;align-items:center;gap:10px">
              <el-radio-group v-model="pairingFilter" size="small">
                <el-radio-button value="OPEN">只看招募中</el-radio-button>
                <el-radio-button value="ALL">全部</el-radio-button>
              </el-radio-group>
              <el-button size="small" @click="loadPairings">刷新</el-button>
            </div>
          </div>
        </template>
        <p class="muted" style="margin-top:0;font-size:13px">预约后选择拼场的同学会在这里发布信息。看中了别人的局可以直接点“加入拼场”，不用重复订场；想自己找人，可在上方选时段预约时勾选“同时发布拼场招募”。</p>
        <div v-if="filteredPairings.length" class="pairing-grid">
          <PairingCard
            v-for="p in filteredPairings"
            :key="p.id"
            :post="p"
            :busy="pairingBusyId === p.id"
            @join="onJoinPairing"
            @quit="onQuitPairing"
            @close="onClosePairing"
          />
        </div>
        <EmptyState v-else description="该日期暂无符合条件的拼场招募，快来第一个发起吧" />
      </el-card>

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

    <el-dialog v-model="dialog" title="确认预约信息" width="540px" :close-on-click-modal="!submitting">
      <el-form label-position="top">
        <el-form-item label="预约时段"><el-input :model-value="selectedSlot ? `${selectedDate} ${selectedSlot.startTime}-${selectedSlot.endTime}` : ''" disabled /></el-form-item>
        <el-form-item label="使用用途" required><el-input v-model="form.purpose" type="textarea" maxlength="200" show-word-limit placeholder="例如：羽毛球双打、社团活动排练" /></el-form-item>
        <el-form-item label="预约人数（订场占用的名额）"><el-input-number v-model="form.peopleCount" :min="1" :max="selectedSlot?.maxBookablePeople || 1" /></el-form-item>

        <el-divider content-position="left"><strong>场馆共享与临时拼场（可选）</strong></el-divider>
        <el-form-item label="同时发布拼场招募">
          <el-switch v-model="form.pairingEnabled" active-text="我要找球友一起运动" />
        </el-form-item>
        <template v-if="form.pairingEnabled">
          <el-form-item label="拼场场馆与时间（自动取当前预约场地和时段）">
            <el-input :model-value="venue && selectedSlot ? `${venue.name} · ${selectedDate} ${selectedSlot.startTime.slice(0, 5)}-${selectedSlot.endTime.slice(0, 5)}` : ''" disabled />
          </el-form-item>
          <div class="pairing-form-row">
            <el-form-item label="当前人数（你这边已有几人）" required><el-input-number v-model="form.currentPeople" :min="1" :max="venue?.capacity || 200" /></el-form-item>
            <el-form-item label="需要的人数（还需找几人）" required><el-input-number v-model="form.neededPeople" :min="1" :max="20" /></el-form-item>
          </div>
          <el-form-item label="技能水平">
            <el-select v-model="form.skillLevel" style="width:100%">
              <el-option label="不限水平" value="ANY" />
              <el-option label="新手入门" value="BEGINNER" />
              <el-option label="业余进阶" value="INTERMEDIATE" />
              <el-option label="高手约战" value="ADVANCED" />
            </el-select>
          </el-form-item>
          <el-form-item label="其它额外描述">
            <el-input v-model="form.description" type="textarea" :rows="2" maxlength="200" show-word-limit placeholder="例如：羽毛球双打缺两位，水平差不多即可，请自带球拍" />
          </el-form-item>
          <p class="muted" style="font-size:12px;margin-top:-6px">提示：当前人数与需要人数之和不能超过场地容量（{{ venue?.capacity }} 人）；其他选择该场地的登录同学都能看到并申请加入。</p>
        </template>
      </el-form>
      <template #footer><el-button @click="dialog=false" :disabled="submitting">取消</el-button><el-button type="primary" :loading="submitting" @click="submitReservation">{{ form.pairingEnabled ? "提交预约并发布拼场" : "提交预约" }}</el-button></template>
    </el-dialog>

    <el-dialog v-model="waitlistDialog" :title="waitlistSlot ? `候补 ${waitlistSlot.startTime.slice(0, 5)} - ${waitlistSlot.endTime.slice(0, 5)} 时段` : '加入候补'" width="480px">
      <el-alert type="info" :closable="false" show-icon title="先到先得，名额释放后按顺位自动递补">
        <template #default>
          <span style="font-size:12.5px;line-height:1.5">同一时段单独排队，按加入时间先后递补。名额释放时会自动为顺位靠前、且人数装得下的候补生成一笔待审核预约并发送通知；若当前空位不足你的人数，你会继续保留候补资格。</span>
        </template>
      </el-alert>
      <el-form v-if="waitlistSlot" label-position="top" style="margin-top:14px">
        <el-form-item label="候补成功后的预约人数" required>
          <el-input-number v-model="waitlistForm.peopleCount" :min="1" :max="maxWaitlistPeople" />
          <span class="muted" style="margin-left:10px">当前已有 {{ waitlistSlot.waitingCount || 0 }} 人候补，加入后预计排第 {{ (waitlistSlot.waitingCount || 0) + 1 }} 位</span>
        </el-form-item>
        <el-form-item label="候补成功后的使用用途" required>
          <el-input v-model="waitlistForm.purpose" type="textarea" :rows="2" maxlength="200" show-word-limit placeholder="例如：羽毛球双打练习" />
        </el-form-item>
        <p class="muted" style="font-size:12px;margin:0">递补成功后自动生成待审核预约；不再需要时可在“我的预约”或“我的候补”中取消。</p>
      </el-form>
      <template #footer>
        <el-button @click="waitlistDialog = false" :disabled="waitlistSubmitting">取消</el-button>
        <el-button type="warning" :loading="waitlistSubmitting" @click="submitWaitlist">加入候补</el-button>
      </template>
    </el-dialog>
  </PageContainer>
</template>
<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from "vue";
import { useRoute, useRouter } from "vue-router";
import { ElMessage, PageContainer, StatusTag, EmptyState, ImagePreview, ApiError, confirmAction } from "@/shared";
import type { PairingCardVO, PairingSkillLevel, SlotAvailability, VenueDetail } from "@/shared";
import { portalApi } from "../api";
import PairingCard from "../components/PairingCard.vue";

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

const pairings = ref<PairingCardVO[]>([]);
const pairingFilter = ref<"OPEN" | "ALL">("OPEN");
const pairingBusyId = ref<string | null>(null);
const waitlistDialog = ref(false);
const waitlistSubmitting = ref(false);
const waitlistSlot = ref<SlotAvailability | null>(null);
const waitlistBusyId = ref<string | null>(null);
const waitlistForm = reactive({ peopleCount: 1, purpose: "" });
const maxWaitlistPeople = computed(() => venue.value ? Math.max(1, Math.min(venue.value.capacity, venue.value.rules.maxPeoplePerBooking)) : 1);
const filteredPairings = computed(() =>
  pairingFilter.value === "OPEN" ? pairings.value.filter((p) => p.status === "OPEN") : pairings.value
);

async function loadSlots() {
  if (!selectedDate.value) return;
  try { slots.value = (await portalApi.slots(venueId, selectedDate.value)).items; }
  catch (e) { ElMessage.error(e instanceof Error ? e.message : "时段加载失败"); }
}
async function loadPairings() {
  if (!selectedDate.value) return;
  try { pairings.value = await portalApi.venuePairings(venueId, selectedDate.value); }
  catch (e) { ElMessage.warning(e instanceof Error ? e.message : "拼场信息加载失败"); }
}
function onDateChange() { loadSlots(); loadPairings(); }
async function loadReviews(page = 1) {
  const data = await portalApi.reviews(venueId, page);
  reviews.value = data.items; reviewTotal.value = data.total;
}
async function init() {
  loading.value = true; error.value = null;
  try { venue.value = await portalApi.venue(venueId); await Promise.all([loadSlots(), loadPairings(), loadReviews(1)]); }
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
// 手机通过局域网 HTTP 访问时不是安全上下文，crypto.randomUUID 不可用；用 getRandomValues 生成 UUID v4。
function newDraftKey() {
  if (typeof crypto.randomUUID === "function") return crypto.randomUUID();
  const bytes = crypto.getRandomValues(new Uint8Array(16));
  bytes[6] = (bytes[6] & 0x0f) | 0x40;
  bytes[8] = (bytes[8] & 0x3f) | 0x80;
  const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}
const draftKey = ref(newDraftKey());
const form = reactive({
  purpose: "",
  peopleCount: 1,
  pairingEnabled: false,
  currentPeople: 2,
  neededPeople: 2,
  skillLevel: "ANY" as PairingSkillLevel,
  description: "",
});

// 修改核心选项时换用新幂等键；纯网络重试（不改参数）沿用原键防重复建单
watch(
  () => [selectedSlot.value?.slotId, form.peopleCount, form.purpose.trim(), form.pairingEnabled, form.currentPeople, form.neededPeople, form.skillLevel, form.description.trim()],
  () => { draftKey.value = newDraftKey(); }
);

function openReserve(s: SlotAvailability) {
  selectedSlot.value = s;
  form.purpose = "";
  form.peopleCount = Math.min(2, s.maxBookablePeople || 1);
  form.currentPeople = Math.min(form.peopleCount, venue.value?.capacity || 2);
  form.neededPeople = Math.max(1, Math.min(2, (venue.value?.capacity || 10) - form.currentPeople));
  form.skillLevel = "ANY";
  form.description = "";
  form.pairingEnabled = false;
  draftKey.value = newDraftKey();
  dialog.value = true;
}

async function submitReservation() {
  if (!selectedSlot.value || !venue.value) return;
  if (!form.purpose.trim()) { ElMessage.warning("请填写使用用途"); return; }
  if (form.pairingEnabled && form.currentPeople + form.neededPeople > venue.value.capacity) {
    ElMessage.warning(`当前人数与需要人数之和不能超过场地容量 ${venue.value.capacity} 人`);
    return;
  }
  submitting.value = true;
  try {
    const pairing = form.pairingEnabled
      ? { currentPeople: form.currentPeople, neededPeople: form.neededPeople, skillLevel: form.skillLevel, description: form.description.trim() || undefined }
      : undefined;
    const created = await portalApi.createReservation({
      venueId: venue.value.id, slotId: selectedSlot.value.slotId, bookingDate: selectedDate.value,
      purpose: form.purpose.trim(), peopleCount: form.peopleCount, pairing
    }, draftKey.value);
    dialog.value = false;
    ElMessage.success(form.pairingEnabled ? "预约已提交，拼场招募已同步发布" : "预约已提交，等待审核");
    router.push(`/reservations/${created.id}`);
  } catch (e) {
    if (e instanceof ApiError && e.code === "DUPLICATE_ACTIVE_RESERVATION") {
      if (await confirmAction({ title: "你已有该时段的有效预约", message: "同一时段已有待审核或已通过的预约，是否前往“我的预约”查看？", confirmText: "查看我的预约" })) { dialog.value = false; router.push("/reservations"); }
    }
    else if (e instanceof ApiError && e.code === "SLOT_FULL") { ElMessage.warning("手慢了，该时段余量已变化，已为你刷新"); await loadSlots(); }
    else if (e instanceof ApiError && (e.code === "SLOT_UNAVAILABLE" || e.code === "IDEMPOTENCY_KEY_REUSED")) { draftKey.value = newDraftKey(); await loadSlots(); ElMessage.error(e.message); }
    else if (e instanceof ApiError && e.code === "PAIRING_NUMBERS_INVALID") { ElMessage.error(e.message + "，调整人数后可直接再次提交"); await loadSlots(); }
    else ElMessage.error(e instanceof Error ? e.message : "提交失败，可稍后重试");
  } finally { submitting.value = false; }
}

async function runPairingAction(id: string, fn: () => Promise<unknown>, okMsg: string) {
  pairingBusyId.value = id;
  try { await fn(); ElMessage.success(okMsg); await Promise.all([loadPairings(), loadSlots()]); }
  catch (e) { ElMessage.error(e instanceof Error ? e.message : "操作失败"); await loadPairings(); }
  finally { pairingBusyId.value = null; }
}
function onJoinPairing(id: string, peopleCount: number) { runPairingAction(id, () => portalApi.joinPairing(id, peopleCount), "已加入拼场，祝你运动愉快！"); }
function onQuitPairing(id: string) { runPairingAction(id, () => portalApi.quitPairing(id), "已退出该拼场"); }
async function onClosePairing(id: string) {
  if (!(await confirmAction({ title: "结束拼场招募？", message: "结束后其他用户将不能再申请加入该拼场。", confirmText: "结束招募" }))) return;
  runPairingAction(id, () => portalApi.closePairing(id), "拼场招募已结束");
}

function openWaitlist(s: SlotAvailability) {
  waitlistSlot.value = s;
  waitlistForm.peopleCount = Math.min(2, maxWaitlistPeople.value);
  waitlistForm.purpose = "";
  waitlistDialog.value = true;
}
async function submitWaitlist() {
  if (!waitlistSlot.value) return;
  if (!waitlistForm.purpose.trim()) { ElMessage.warning("请填写候补成功后的使用用途"); return; }
  waitlistSubmitting.value = true;
  try {
    const created = await portalApi.joinWaitlist({
      slotId: waitlistSlot.value.slotId, bookingDate: selectedDate.value,
      peopleCount: waitlistForm.peopleCount, purpose: waitlistForm.purpose.trim()
    });
    waitlistDialog.value = false;
    ElMessage.success(`已加入候补，当前排第 ${created.position} 位`);
    await loadSlots();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : "加入候补失败");
    await loadSlots();
  } finally { waitlistSubmitting.value = false; }
}
async function leaveWaitlist(s: SlotAvailability) {
  if (!s.myWaitlistId) return;
  if (!(await confirmAction({ title: "取消候补？", message: `取消后你在 ${s.startTime.slice(0, 5)}-${s.endTime.slice(0, 5)} 时段的候补顺位将失效。`, confirmText: "取消候补" }))) return;
  waitlistBusyId.value = s.myWaitlistId;
  try {
    await portalApi.cancelWaitlist(s.myWaitlistId);
    ElMessage.success("已取消候补");
    await loadSlots();
  } catch (e) { ElMessage.error(e instanceof Error ? e.message : "取消候补失败"); await loadSlots(); }
  finally { waitlistBusyId.value = null; }
}
onMounted(init);
</script>
<style scoped>
.pairing-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(320px, 1fr)); gap: 14px; }
.pairing-form-row { display: flex; gap: 20px; flex-wrap: wrap; }
</style>

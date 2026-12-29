<template>
  <PageContainer title="我的拼场" subtitle="查看我发起的拼场招募与我已加入的球局" :loading="loading" :error="error" @retry="init">
    <template #actions>
      <el-button type="primary" @click="openCreate">为已有预约发布拼场</el-button>
      <el-button @click="load">刷新</el-button>
    </template>

    <div style="margin-bottom:16px">
      <el-radio-group v-model="tab">
        <el-radio-button value="ALL">全部</el-radio-button>
        <el-radio-button value="ORGANIZED">我发起的</el-radio-button>
        <el-radio-button value="JOINED">我参加的</el-radio-button>
      </el-radio-group>
    </div>

    <div v-if="filtered.length" class="my-pairing-grid">
      <PairingCard
        v-for="p in filtered"
        :key="p.id"
        :post="p"
        :busy="busyId === p.id"
        show-date
        @join="(id, n) => run(id, () => portalApi.joinPairing(id, n), '已加入拼场')"
        @quit="(id) => run(id, () => portalApi.quitPairing(id), '已退出拼场')"
        @close="onClose"
      />
    </div>
    <EmptyState v-else description="暂无相关拼场记录，去场地详情页选一个时段发起拼场吧" />

    <el-dialog v-model="dialog" title="为已有预约发布拼场" width="520px">
      <el-form label-position="top">
        <el-form-item label="选择我尚未开始的有效预约" required>
          <el-select v-model="createForm.reservationId" style="width:100%" placeholder="请选择预约">
            <el-option v-for="r in candidateReservations" :key="r.id" :label="`${r.venueName} · ${r.bookingDate} ${r.startTime.slice(0, 5)}-${r.endTime.slice(0, 5)}`" :value="r.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="selectedCandidate" label="拼场场馆与时间">
          <el-input :model-value="`${selectedCandidate.venueName} · ${selectedCandidate.bookingDate} ${selectedCandidate.startTime.slice(0, 5)}-${selectedCandidate.endTime.slice(0, 5)}`" disabled />
        </el-form-item>
        <div class="pairing-form-row">
          <el-form-item label="当前人数" required><el-input-number v-model="createForm.currentPeople" :min="1" :max="200" /></el-form-item>
          <el-form-item label="需要的人数" required><el-input-number v-model="createForm.neededPeople" :min="1" :max="20" /></el-form-item>
        </div>
        <el-form-item label="技能水平">
          <el-select v-model="createForm.skillLevel" style="width:100%">
            <el-option label="不限水平" value="ANY" />
            <el-option label="新手入门" value="BEGINNER" />
            <el-option label="业余进阶" value="INTERMEDIATE" />
            <el-option label="高手约战" value="ADVANCED" />
          </el-select>
        </el-form-item>
        <el-form-item label="额外描述">
          <el-input v-model="createForm.description" type="textarea" :rows="3" maxlength="200" show-word-limit placeholder="补充运动方式、装备或水平要求（选填）" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitCreate">发布拼场</el-button>
      </template>
    </el-dialog>
  </PageContainer>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from "vue";
import { ElMessage, PageContainer, EmptyState, confirmAction } from "@/shared";
import type { PairingCardVO, PairingSkillLevel, ReservationSummary } from "@/shared";
import { portalApi } from "../api";
import PairingCard from "../components/PairingCard.vue";

const list = ref<PairingCardVO[]>([]);
const loading = ref(false);
const error = ref<string | null>(null);
const tab = ref<"ALL" | "ORGANIZED" | "JOINED">("ALL");
const busyId = ref<string | null>(null);

const filtered = computed(() => {
  if (tab.value === "ORGANIZED") return list.value.filter((p) => p.myStatus === "ORGANIZER");
  if (tab.value === "JOINED") return list.value.filter((p) => p.myStatus === "JOINED");
  return list.value;
});

async function load() {
  try { list.value = await portalApi.myPairings(); }
  catch (e) { ElMessage.error(e instanceof Error ? e.message : "拼场列表加载失败"); }
}
async function init() {
  loading.value = true; error.value = null;
  try { await load(); }
  catch (e) { error.value = e instanceof Error ? e.message : "加载失败"; }
  finally { loading.value = false; }
}

async function onClose(id: string) {
  if (await confirmAction({ title: "结束拼场招募？", message: "结束后其他用户将不能再申请加入该拼场。", confirmText: "结束招募" })) {
    await run(id, () => portalApi.closePairing(id), "拼场招募已结束");
  }
}

async function run(id: string, fn: () => Promise<unknown>, okMsg: string) {
  busyId.value = id;
  try { await fn(); ElMessage.success(okMsg); await load(); }
  catch (e) { ElMessage.error(e instanceof Error ? e.message : "操作失败"); await load(); }
  finally { busyId.value = null; }
}

const dialog = ref(false);
const submitting = ref(false);
const candidates = ref<ReservationSummary[]>([]);
const createForm = reactive({ reservationId: "", currentPeople: 2, neededPeople: 2, skillLevel: "ANY" as PairingSkillLevel, description: "" });
const candidateReservations = computed(() => {
  const activeRids = new Set(list.value.filter((p) => p.status !== "CANCELLED").map((p) => p.reservationId));
  return candidates.value.filter((r) => !activeRids.has(r.id));
});
const selectedCandidate = computed(() => candidates.value.find((r) => r.id === createForm.reservationId));

async function openCreate() {
  try {
    const page = await portalApi.myReservations(undefined, 1, 100);
    candidates.value = page.items.filter((r) => r.status === "PENDING" || r.status === "APPROVED");
    createForm.reservationId = candidateReservations.value[0]?.id || "";
    createForm.currentPeople = 2;
    createForm.neededPeople = 2;
    createForm.skillLevel = "ANY";
    createForm.description = "";
    dialog.value = true;
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : "可拼场的预约加载失败");
  }
}

async function submitCreate() {
  if (!createForm.reservationId) { ElMessage.warning("请选择要关联的预约"); return; }
  submitting.value = true;
  try {
    await portalApi.createPairing({
      reservationId: createForm.reservationId,
      currentPeople: createForm.currentPeople,
      neededPeople: createForm.neededPeople,
      skillLevel: createForm.skillLevel,
      description: createForm.description.trim() || undefined
    });
    dialog.value = false;
    ElMessage.success("拼场招募已发布，其他同学可在场地详情页看到");
    await load();
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : "发布失败");
    await load();
  } finally { submitting.value = false; }
}
onMounted(init);
</script>
<style scoped>
.my-pairing-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(340px, 1fr)); gap: 14px; }
.pairing-form-row { display: flex; gap: 20px; flex-wrap: wrap; }
</style>

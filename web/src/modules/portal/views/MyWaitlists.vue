<template>
  <PageContainer title="我的候补" subtitle="先到先得，名额释放后按顺位自动递补" :loading="loading" :error="error" @retry="init">
    <template #actions>
      <el-button type="primary" @click="$router.push('/')">去预约场地</el-button>
      <el-button @click="load">刷新</el-button>
    </template>

    <div class="waitlist-rule">
      <strong>候补规则</strong>
      <span>同一时段单独排队，按加入时间先到先得；释放几个名额就依次递补几人。轮到但当前空位装不下你申请的人数时，会先顺延给后面装得下的人，你的候补资格继续保留。递补成功会自动生成一笔待审核预约，并发送站内通知。</span>
    </div>

    <div style="margin-bottom:16px">
      <el-radio-group v-model="tab">
        <el-radio-button value="ALL">全部</el-radio-button>
        <el-radio-button value="WAITING">排队中</el-radio-button>
        <el-radio-button value="PROMOTED">已递补</el-radio-button>
      </el-radio-group>
    </div>

    <div v-if="filtered.length" class="waitlist-list">
      <div v-for="w in filtered" :key="w.id" class="waitlist-card">
        <div class="row-between">
          <div>
            <strong style="font-size:16px">{{ w.venueName }}</strong>
            <el-tag size="small" :type="tagType(w.status)" effect="plain" style="margin-left:8px">{{ statusLabel(w.status) }}</el-tag>
          </div>
          <div style="display:flex;gap:8px;align-items:center">
            <el-button v-if="w.status === 'WAITING'" link type="warning" :loading="busyId === w.id" @click="cancel(w)">取消候补</el-button>
            <el-button v-if="w.status === 'PROMOTED' && w.promotedReservationId" link type="primary" @click="$router.push(`/reservations/${w.promotedReservationId}`)">查看预约</el-button>
          </div>
        </div>
        <p class="muted" style="margin:10px 0 6px">{{ w.venueLocation }} · {{ w.bookingDate }} {{ w.startTime.slice(0, 5) }}-{{ w.endTime.slice(0, 5) }} · 预约 {{ w.peopleCount }} 人</p>
        <p style="margin:0 0 6px">用途：{{ w.purpose }}</p>
        <p v-if="w.status === 'WAITING'" class="waitlist-rank">
          当前排第 <strong>{{ w.position }}</strong> 位，共 {{ w.waitingCount }} 人候补 · 加入时间 {{ w.createdAt }}
        </p>
        <p v-else-if="w.status === 'PROMOTED'" class="waitlist-ok">
          已为你自动生成待审核预约（编号 {{ w.promotedReservationId }}），请前往“我的预约”查看审核进度。
        </p>
        <p v-else class="muted" style="margin:0">{{ w.statusReason || (w.status === 'EXPIRED' ? '时段已开始，候补自动过期' : '候补已取消') }} · {{ w.updatedAt }}</p>
      </div>
    </div>
    <EmptyState v-else description="暂无相关候补记录，去场地详情页选择一个已满的时段加入候补吧" />
  </PageContainer>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { ElMessage, PageContainer, EmptyState, confirmAction } from "@/shared";
import type { WaitlistEntryVO, WaitlistStatus } from "@/shared";
import { portalApi } from "../api";

const list = ref<WaitlistEntryVO[]>([]);
const loading = ref(false);
const error = ref<string | null>(null);
const tab = ref<"ALL" | "WAITING" | "PROMOTED">("ALL");
const busyId = ref<string | null>(null);

const filtered = computed(() => {
  if (tab.value === "WAITING") return list.value.filter((w) => w.status === "WAITING");
  if (tab.value === "PROMOTED") return list.value.filter((w) => w.status === "PROMOTED");
  return list.value;
});

function statusLabel(status: WaitlistStatus) {
  return { WAITING: "排队中", PROMOTED: "已递补", CANCELLED: "已取消", EXPIRED: "已过期" }[status] || status;
}
function tagType(status: WaitlistStatus): "warning" | "success" | "info" {
  if (status === "WAITING") return "warning";
  if (status === "PROMOTED") return "success";
  return "info";
}

async function load() {
  try { list.value = await portalApi.myWaitlists(); }
  catch (e) { ElMessage.error(e instanceof Error ? e.message : "候补列表加载失败"); }
}
async function init() {
  loading.value = true; error.value = null;
  try { await load(); }
  catch (e) { error.value = e instanceof Error ? e.message : "加载失败"; }
  finally { loading.value = false; }
}
async function cancel(w: WaitlistEntryVO) {
  if (!(await confirmAction({ title: "取消候补？", message: `取消后你在 ${w.bookingDate} ${w.startTime.slice(0, 5)}-${w.endTime.slice(0, 5)} 时段的候补顺位将失效。`, confirmText: "取消候补" }))) return;
  busyId.value = w.id;
  try { await portalApi.cancelWaitlist(w.id); ElMessage.success("已取消候补"); await load(); }
  catch (e) { ElMessage.error(e instanceof Error ? e.message : "取消候补失败"); await load(); }
  finally { busyId.value = null; }
}
onMounted(init);
</script>
<style scoped>
.waitlist-rule { display: flex; gap: 14px; align-items: flex-start; padding: 14px 18px; margin-bottom: 18px; border: 1px solid #EBE2D1; border-radius: 10px; background: #FDFAF3; color: #23272F; font-size: 13px; line-height: 1.6; }
.waitlist-rule strong { flex: none; color: #A37D2C; font-size: 14px; }
.waitlist-list { display: flex; flex-direction: column; gap: 12px; }
.waitlist-card { padding: 16px 18px; background: #fff; border: 1px solid #e2e8f0; border-radius: 10px; }
.waitlist-card p { font-size: 13px; line-height: 1.5; }
.waitlist-rank { color: #b45309; font-size: 13.5px !important; }
.waitlist-rank strong { color: #A20040; font-size: 18px; }
.waitlist-ok { color: #09794E; font-size: 13.5px !important; }
@media (max-width: 760px) {
  .waitlist-rule { flex-direction: column; gap: 6px; padding: 12px 14px; }
  .waitlist-card { padding: 14px; }
}
</style>

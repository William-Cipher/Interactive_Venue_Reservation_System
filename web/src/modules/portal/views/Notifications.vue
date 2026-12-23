<template>
  <PageContainer title="通知与公告" subtitle="个人预约状态变动通知与校园公共公告">
    <template #actions><el-button @click="markAll">全部标为已读</el-button></template>
    <el-tabs v-model="tab">
      <el-tab-pane label="个人通知" name="notifications">
        <div class="toolbar"><el-checkbox v-model="onlyUnread" label="只看未读" @change="loadNotices(1)" /></div>
        <div v-for="n in notices" :key="n.id" class="notice-row" :class="{ unread: !n.isRead }" @click="openNotice(n)">
          <div class="row-between"><strong>{{ n.title }}</strong><el-tag v-if="!n.isRead" size="small" type="danger">未读</el-tag></div>
          <p>{{ n.content }}</p><p class="muted" style="margin:0">{{ n.createdAt }}</p>
        </div>
        <EmptyState v-if="!notices.length" description="暂无个人通知" />
        <div class="pagination-bar"><el-pagination background layout="prev, pager, next" :total="noticeTotal" :page-size="10" @current-change="loadNotices" /></div>
      </el-tab-pane>
      <el-tab-pane label="公共公告" name="announcements">
        <el-card v-for="a in announcements" :key="a.id" style="margin-bottom:12px">
          <h4 style="margin:0 0 10px">{{ a.title }}</h4><p style="white-space:pre-wrap">{{ a.content }}</p><span class="muted">发布时间：{{ a.publishedAt }}</span>
        </el-card>
        <EmptyState v-if="!announcements.length" description="暂无公共公告" />
      </el-tab-pane>
    </el-tabs>
  </PageContainer>
</template>
<script setup lang="ts">
import { onMounted, ref } from "vue";
import { useRouter } from "vue-router";
import { ElMessage, PageContainer, EmptyState } from "@/shared";
import type { NotificationVO, AnnouncementVO } from "@/shared";
import { portalApi } from "../api";

const router = useRouter();
const tab = ref("notifications"); const onlyUnread = ref(false);
const notices = ref<NotificationVO[]>([]); const noticeTotal = ref(0); const announcements = ref<AnnouncementVO[]>([]);

async function loadNotices(page = 1) {
  const d = await portalApi.notifications(onlyUnread.value ? false : undefined, page);
  notices.value = d.items; noticeTotal.value = d.total;
}
async function openNotice(n: NotificationVO) {
  try { if (!n.isRead) await portalApi.readNotification(n.id); } catch { /* navigation still allowed */ }
  if (n.bizType === "RESERVATION" && n.bizId) router.push(`/reservations/${n.bizId}`);
  else loadNotices(1);
}
async function markAll() { const r = await portalApi.readAllNotifications(); ElMessage.success(`已将 ${r.updatedCount} 条通知标为已读`); await loadNotices(1); }
onMounted(async () => { await Promise.all([loadNotices(1), portalApi.announcements().then((d) => { announcements.value = d.items; })]); });
</script>
<style scoped>
.notice-row { padding: 16px; background: #fff; border: 1px solid #e2e8f0; border-radius: 8px; margin-bottom: 10px; cursor: pointer; }
.notice-row.unread { border-left: 4px solid #f56c6c; background: #fffafa; }
</style>

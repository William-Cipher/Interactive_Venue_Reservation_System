<template>
  <div class="pairing-card">
    <div class="pc-top">
      <el-tag size="small" :type="skillTagType" effect="dark" round>{{ skillLabel }}</el-tag>
      <strong class="pc-time">{{ post.startTime?.slice(0, 5) }}–{{ post.endTime?.slice(0, 5) }}</strong>
      <el-tag size="small" :type="statusTagType" effect="light">{{ statusLabel }}</el-tag>
    </div>
    <div class="pc-meta muted">发起人：{{ post.organizerName }}<span v-if="showDate"> · {{ post.bookingDate }}</span></div>
    <div class="pc-numbers">
      <span>当前 <strong>{{ post.currentPeople }}</strong> 人</span>
      <span>招募 <strong>{{ post.neededPeople }}</strong> 人</span>
      <span>已加入 {{ post.joinedPeople }} 人</span>
      <el-tag v-if="post.status === 'OPEN'" size="small" type="danger" effect="plain">还差 {{ post.remainingPeople }} 人</el-tag>
    </div>
    <p class="pc-desc">{{ post.description || "发起人未填写额外说明，可加入后自行沟通细节" }}</p>
    <div class="pc-actions">
      <template v-if="post.myStatus === 'ORGANIZER'">
        <span class="muted small-text">这是你发布的拼场</span>
        <el-button v-if="post.status === 'OPEN' || post.status === 'FULL'" size="small" :loading="busy" @click="$emit('close', post.id)">结束招募</el-button>
      </template>
      <template v-else-if="post.myStatus === 'JOINED'">
        <span class="joined-text">你已加入该拼场</span>
        <el-button size="small" :loading="busy" @click="$emit('quit', post.id)">退出拼场</el-button>
      </template>
      <template v-else-if="post.status === 'OPEN'">
        <el-input-number v-model="joinCount" size="small" :min="1" :max="Math.max(1, post.remainingPeople)" aria-label="加入人数" />
        <el-button type="primary" size="small" :loading="busy" @click="$emit('join', post.id, joinCount)">加入拼场</el-button>
      </template>
      <template v-else>
        <el-button size="small" disabled>{{ post.status === 'FULL' ? '人数已满' : '招募已结束' }}</el-button>
      </template>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from "vue";
import type { PairingCardVO } from "@/shared";

const props = withDefaults(defineProps<{ post: PairingCardVO; busy?: boolean; showDate?: boolean }>(), { busy: false, showDate: false });
defineEmits<{
  join: [id: string, peopleCount: number];
  quit: [id: string];
  close: [id: string];
}>();

const joinCount = ref(1);
watch(() => props.post.remainingPeople, (rem) => { if (joinCount.value > Math.max(1, rem)) joinCount.value = Math.max(1, rem); });

const skillLabel = computed(() => ({ ANY: "水平不限", BEGINNER: "新手入门", INTERMEDIATE: "业余进阶", ADVANCED: "高手约战" } as Record<string, string>)[props.post.skillLevel] || props.post.skillLevel);
const skillTagType = computed(() => ({ ANY: "info", BEGINNER: "success", INTERMEDIATE: "warning", ADVANCED: "danger" } as Record<string, string>)[props.post.skillLevel] || "info");
const statusLabel = computed(() => ({ OPEN: "招募中", FULL: "已满员", CLOSED: "已结束", CANCELLED: "已取消" } as Record<string, string>)[props.post.status] || props.post.status);
const statusTagType = computed(() => ({ OPEN: "success", FULL: "warning", CLOSED: "info", CANCELLED: "info" } as Record<string, string>)[props.post.status] || "info");
</script>

<style scoped>
.pairing-card { border: 1px solid #e8edf5; border-radius: 10px; padding: 14px 16px; background: #fff; display: flex; flex-direction: column; gap: 8px; }
.pc-top { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.pc-time { font-size: 15px; color: #1e293b; margin-right: auto; }
.pc-meta { font-size: 12.5px; }
.pc-numbers { display: flex; align-items: center; flex-wrap: wrap; gap: 12px; font-size: 13px; color: #334155; }
.pc-desc { margin: 2px 0; font-size: 12.5px; color: #475569; line-height: 1.5; min-height: 18px; }
.pc-actions { display: flex; align-items: center; justify-content: flex-end; gap: 8px; margin-top: 2px; }
.small-text { font-size: 12px; margin-right: auto; }
.joined-text { font-size: 12.5px; color: #16a34a; margin-right: auto; }
</style>

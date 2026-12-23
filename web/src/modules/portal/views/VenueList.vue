<template>
  <PageContainer title="预约校园场地" subtitle="查看开放场地、评分与实时时段余量" :loading="loading" :error="error" @retry="load">
    <template #actions>
      <el-button @click="$router.push('/notifications')">查看公告</el-button>
    </template>
    <div class="toolbar">
      <el-input v-model="query.keyword" placeholder="搜索场地名称或位置" clearable style="width:260px" @keyup.enter="search" />
      <el-select v-model="query.type" placeholder="场地类型" clearable style="width:180px">
        <el-option v-for="t in types" :key="t" :label="t" :value="t" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
    </div>
    <div v-if="items.length" class="card-grid">
      <el-card v-for="v in items" :key="v.id" class="venue-card" shadow="hover" @click="$router.push(`/venues/${v.id}`)">
        <div class="venue-cover"><img v-if="v.coverUrl" :src="v.coverUrl" alt="场地封面" /><span v-else>{{ v.type }} · 校园空间</span></div>
        <div class="row-between"><strong style="font-size:17px">{{ v.name }}</strong><StatusTag kind="venue" :value="v.status" /></div>
        <p class="muted">{{ v.location }} · 容量 {{ v.capacity }} 人</p>
        <div class="row-between"><span>⭐ {{ v.ratingSummary.avgRating.toFixed(1) }}（{{ v.ratingSummary.reviewCount }} 条评价）</span><el-button link type="primary">查看时段</el-button></div>
      </el-card>
    </div>
    <EmptyState v-else description="没有符合条件的场地" />
    <div class="pagination-bar"><el-pagination background layout="total, prev, pager, next" :total="total" :page-size="query.pageSize" :current-page="query.page" @current-change="onPage" /></div>
  </PageContainer>
</template>
<script setup lang="ts">
import { onMounted, reactive, ref } from "vue";
import { PageContainer, EmptyState, StatusTag } from "@/shared";
import type { VenueSummary } from "@/shared";
import { portalApi } from "../api";

const types = ["研讨室", "报告厅", "体育场馆", "创新空间", "活动室"];
const items = ref<VenueSummary[]>([]);
const total = ref(0);
const loading = ref(false);
const error = ref<string | null>(null);
const query = reactive({ keyword: "", type: undefined as string | undefined, page: 1, pageSize: 9 });

async function load() {
  loading.value = true; error.value = null;
  try {
    const data = await portalApi.venues({ keyword: query.keyword || undefined, type: query.type, page: query.page, pageSize: query.pageSize });
    items.value = data.items; total.value = data.total;
  } catch (e) { error.value = e instanceof Error ? e.message : "加载失败"; }
  finally { loading.value = false; }
}
function search() { query.page = 1; load(); }
function reset() { query.keyword = ""; query.type = undefined; search(); }
function onPage(p: number) { query.page = p; load(); }
onMounted(load);
</script>

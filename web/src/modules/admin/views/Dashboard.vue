<template>
  <PageContainer title="运营统计看板" subtitle="按预约使用日期统计；场管仅查看负责范围" :loading="loading" :error="error" @retry="load">
    <div class="toolbar">
      <el-date-picker v-model="range" type="daterange" value-format="YYYY-MM-DD" :clearable="false" @change="load" />
      <el-button type="primary" @click="load">刷新</el-button>
    </div>
    <template v-if="data">
      <el-row :gutter="16" class="stat-cards">
        <el-col :span="6"><el-card><div class="muted">预约总数</div><div class="stat-num">{{ data.bookingTotal }}</div></el-card></el-col>
        <el-col :span="6"><el-card><div class="muted">待审核</div><div class="stat-num" style="color:#d97706">{{ data.statusCounts.PENDING }}</div></el-card></el-col>
        <el-col :span="6"><el-card><div class="muted">已完成</div><div class="stat-num" style="color:#16a34a">{{ data.statusCounts.COMPLETED }}</div></el-card></el-col>
        <el-col :span="6"><el-card><div class="muted">已签到进行中</div><div class="stat-num" style="color:#0d9488">{{ data.statusCounts.CHECKED_IN }}</div></el-card></el-col>
      </el-row>
      <el-row :gutter="16" style="margin-top:18px">
        <el-col :span="14"><el-card><template #header>每日预约与完成趋势</template><div ref="lineRef" class="chart" /></el-card></el-col>
        <el-col :span="10"><el-card><template #header>场地预约量 Top 10</template><div ref="barRef" class="chart" /></el-card></el-col>
      </el-row>
    </template>
  </PageContainer>
</template>
<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from "vue";
import * as echarts from "echarts/core";
import { BarChart, LineChart } from "echarts/charts";
import { GridComponent, LegendComponent, TooltipComponent } from "echarts/components";
import { CanvasRenderer } from "echarts/renderers";

// 按需注册：统计看板只用到折线图 / 柱状图 + 坐标系 / 提示 / 图例 + Canvas 渲染器
echarts.use([LineChart, BarChart, GridComponent, TooltipComponent, LegendComponent, CanvasRenderer]);
import { PageContainer } from "@/shared";
import type { StatsOverview } from "@/shared";
import { adminApi } from "../api";

function fmt(offsetDays: number) { const d = new Date(); d.setDate(d.getDate() + offsetDays); const p = (n: number) => String(n).padStart(2, "0"); return `${d.getFullYear()}-${p(d.getMonth()+1)}-${p(d.getDate())}`; }
const range = ref<string[]>([fmt(-13), fmt(0)]);
const data = ref<StatsOverview | null>(null);
const loading = ref(false); const error = ref<string | null>(null);
const lineRef = ref<HTMLElement | null>(null); const barRef = ref<HTMLElement | null>(null);
let lineChart: ReturnType<typeof echarts.init> | null = null;
let barChart: ReturnType<typeof echarts.init> | null = null;

async function load() {
  if (!range.value || range.value.length !== 2) return;
  loading.value = true; error.value = null;
  try { data.value = await adminApi.stats({ from: range.value[0], to: range.value[1] }); }
  catch (e) { error.value = e instanceof Error ? e.message : "统计加载失败"; }
  finally { loading.value = false; }
  await nextTick();
  render();
}
function render() {
  if (!data.value || !lineRef.value || !barRef.value) return;
  lineChart?.dispose(); barChart?.dispose();
  lineChart = echarts.init(lineRef.value); barChart = echarts.init(barRef.value);
  lineChart.setOption({ tooltip: { trigger: "axis" }, legend: {}, grid: { left: 40, right: 20, top: 45, bottom: 30 }, xAxis: { type: "category", data: data.value.dailyTrend.map((x) => x.date.slice(5)) }, yAxis: { type: "value", minInterval: 1 }, series: [{ name: "预约量", type: "line", smooth: true, data: data.value.dailyTrend.map((x) => x.bookingCount) }, { name: "完成量", type: "bar", data: data.value.dailyTrend.map((x) => x.completedCount) }] });
  barChart.setOption({ tooltip: {}, grid: { left: 20, right: 24, top: 20, bottom: 30, containLabel: true }, xAxis: { type: "value", minInterval: 1 }, yAxis: { type: "category", axisLabel: { width: 110, overflow: "truncate" }, data: [...data.value.venueRanking].reverse().map((x) => x.venueName) }, series: [{ type: "bar", data: [...data.value.venueRanking].reverse().map((x) => x.bookingCount), itemStyle: { color: "#1d4ed8" } }] });
}
function resize() { lineChart?.resize(); barChart?.resize(); }
onMounted(() => { load(); window.addEventListener("resize", resize); });
onBeforeUnmount(() => { window.removeEventListener("resize", resize); lineChart?.dispose(); barChart?.dispose(); });
</script>

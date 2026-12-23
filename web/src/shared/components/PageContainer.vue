<template>
  <section class="page-container">
    <header class="page-header">
      <div><h2>{{ title }}</h2><p v-if="subtitle" class="muted">{{ subtitle }}</p></div>
      <div class="page-actions"><slot name="actions" /></div>
    </header>
    <el-skeleton v-if="loading" :rows="6" animated />
    <el-result v-else-if="error" icon="error" title="加载失败" :sub-title="error"><template #extra><el-button type="primary" @click="$emit('retry')">重新加载</el-button></template></el-result>
    <slot v-else />
  </section>
</template>
<script setup lang="ts">
defineProps<{ title: string; subtitle?: string; loading?: boolean; error?: string | null }>();
defineEmits<{ retry: [] }>();
</script>

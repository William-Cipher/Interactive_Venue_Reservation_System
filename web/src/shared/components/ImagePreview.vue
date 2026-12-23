<template><el-image v-if="urls.length" :src="urls[initialIndex || 0]" :preview-src-list="urls" fit="cover" preview-teleported class="preview-image" /><div v-else class="image-placeholder">{{ placeholder }}</div></template>
<script setup lang="ts">
withDefaults(defineProps<{ urls: string[]; initialIndex?: number; placeholder?: string }>(), { initialIndex: 0, placeholder: "暂无图片" });
</script>

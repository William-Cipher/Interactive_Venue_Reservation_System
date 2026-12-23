<template><el-tag :type="meta.type" size="small" effect="light">{{ meta.label }}</el-tag></template>
<script setup lang="ts">
import { computed } from "vue";
import { statusMeta } from "../constants/enums";
const props = defineProps<{ kind: "reservation" | "slot" | "venue" | "review"; value: string }>();
const meta = computed(() => statusMeta(props.kind, props.value));
</script>

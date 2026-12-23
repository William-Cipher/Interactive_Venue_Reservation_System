<template>
  <div class="auth-page">
    <el-card class="auth-card">
      <h2 style="margin-top:0">登录 CIVRS</h2>
      <p class="muted">校园互动场地预约系统 · 学生与教师统一使用 USER 预约权限</p>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @keyup.enter="submit">
        <el-form-item label="账号" prop="account"><el-input v-model="form.account" placeholder="请输入账号" clearable /></el-form-item>
        <el-form-item label="密码" prop="password"><el-input v-model="form.password" type="password" placeholder="请输入密码" show-password /></el-form-item>
        <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" style="margin-bottom:16px" />
        <el-button type="primary" style="width:100%" :loading="loading" @click="submit">登录</el-button>
      </el-form>
      <div class="row-between" style="margin-top:16px">
        <span class="muted">演示账号：student01 / User@123456</span>
        <router-link to="/register" style="color:#1d4ed8">注册账号</router-link>
      </div>
    </el-card>
  </div>
</template>
<script setup lang="ts">
import { reactive, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import type { FormInstance, FormRules } from "element-plus";
import { safeRedirect, useAuthStore } from "@/shared";

const auth = useAuthStore();
const router = useRouter();
const route = useRoute();
const formRef = ref<FormInstance>();
const form = reactive({ account: "", password: "" });
const rules: FormRules = { account: [{ required: true, message: "请输入账号", trigger: "blur" }], password: [{ required: true, message: "请输入密码", trigger: "blur" }] };
const loading = ref(false);
const error = ref("");

async function submit() {
  await formRef.value?.validate().catch(() => Promise.reject());
  loading.value = true; error.value = "";
  try {
    await auth.login(form);
    router.push(safeRedirect(route.query.redirect, "/"));
  } catch (e) {
    error.value = e instanceof Error ? e.message : "登录失败";
  } finally { loading.value = false; }
}
</script>

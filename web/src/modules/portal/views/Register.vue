<template>
  <div class="auth-page">
    <el-card class="auth-card">
      <h2 style="margin-top:0">注册校园账号</h2>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-form-item label="登录账号" prop="account"><el-input v-model="form.account" placeholder="4-32 位字母、数字或下划线" /></el-form-item>
        <el-form-item label="姓名" prop="name"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="学号 / 工号" prop="campusId"><el-input v-model="form.campusId" /></el-form-item>
        <el-form-item label="校园身份" prop="campusIdentity">
          <el-radio-group v-model="form.campusIdentity"><el-radio value="STUDENT">学生</el-radio><el-radio value="TEACHER">教师</el-radio></el-radio-group>
        </el-form-item>
        <el-form-item label="密码" prop="password"><el-input v-model="form.password" type="password" show-password placeholder="8-64 位，含字母和数字" /></el-form-item>
        <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" style="margin-bottom:16px" />
        <el-button type="primary" style="width:100%" :loading="loading" @click="submit">注册并登录</el-button>
      </el-form>
      <div style="margin-top:14px;text-align:right"><router-link to="/login" style="color:#1d4ed8">已有账号？去登录</router-link></div>
    </el-card>
  </div>
</template>
<script setup lang="ts">
import { reactive, ref } from "vue";
import { useRouter } from "vue-router";
import type { FormInstance, FormRules } from "element-plus";
import { useAuthStore } from "@/shared";

const auth = useAuthStore();
const router = useRouter();
const formRef = ref<FormInstance>();
const form = reactive({ account: "", name: "", campusId: "", campusIdentity: "STUDENT" as "STUDENT" | "TEACHER", password: "" });
const rules: FormRules = {
  account: [{ required: true, pattern: /^[A-Za-z0-9_]{4,32}$/, message: "4-32 位字母数字下划线", trigger: "blur" }],
  name: [{ required: true, message: "请输入姓名", trigger: "blur" }],
  campusId: [{ required: true, message: "请输入学号或工号", trigger: "blur" }],
  password: [{ required: true, min: 8, max: 64, message: "长度 8-64 位且含字母和数字", trigger: "blur" }]
};
const loading = ref(false);
const error = ref("");
async function submit() {
  await formRef.value?.validate().catch(() => Promise.reject());
  loading.value = true; error.value = "";
  try { await auth.register({ ...form }); router.push("/"); }
  catch (e) { error.value = e instanceof Error ? e.message : "注册失败"; }
  finally { loading.value = false; }
}
</script>

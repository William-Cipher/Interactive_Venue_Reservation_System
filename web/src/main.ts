import { createApp } from "vue";
import { createPinia } from "pinia";
import ElementPlus from "element-plus";
import zhCn from "element-plus/es/locale/lang/zh-cn";
import "element-plus/dist/index.css";
import "@/styles/index.css";
import App from "./App.vue";
import { router } from "./router";
import { setUnauthorizedHandler, safeRedirect, useAuthStore } from "@/shared";

const app = createApp(App);
const pinia = createPinia();
app.use(pinia).use(router).use(ElementPlus, { locale: zhCn });

setUnauthorizedHandler(() => {
  const auth = useAuthStore(pinia);
  auth.logout();
  const current = router.currentRoute.value;
  if (current.path !== "/login") router.push({ path: "/login", query: { redirect: safeRedirect(current.fullPath, "/") } });
});

app.mount("#app");

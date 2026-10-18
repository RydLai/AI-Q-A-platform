import { createRouter, createWebHistory } from "vue-router";
import { routes } from "@/router/routes";
import { SITE_NAME } from "@/constant/site";

const router = createRouter({
  history: createWebHistory(process.env.BASE_URL),
  routes,
  scrollBehavior(to, from, savedPosition) {
    if (savedPosition) {
      return savedPosition;
    }
    if (to.hash) {
      return { el: to.hash, behavior: "smooth" };
    }
    return { top: 0 };
  },
});

// 路由切换时同步浏览器标题，便于多标签页区分
router.afterEach((to) => {
  const name = typeof to.name === "string" ? to.name : "";
  document.title = name ? `${name} · ${SITE_NAME}` : SITE_NAME;
});

export default router;

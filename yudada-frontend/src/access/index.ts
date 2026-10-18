import router from "@/router";
import { useLoginUserStore } from "@/store/userStore";
import ACCESS_ENUM from "@/access/accessEnum";
import checkAccess from "@/access/checkAccess";
router.beforeEach(async (to) => {
  const store = useLoginUserStore();
  if (!store.loginUser?.userRole) await store.fetchLoginUser();
  const required = (to.meta.access as string) ?? ACCESS_ENUM.NOT_LOGIN;
  if (required === ACCESS_ENUM.NOT_LOGIN) return true;
  if (
    !store.loginUser?.userRole ||
    store.loginUser.userRole === ACCESS_ENUM.NOT_LOGIN
  )
    return { path: "/user/login", query: { redirect: to.fullPath } };
  if (!checkAccess(store.loginUser, required)) return "/noAuth";
  return true;
});

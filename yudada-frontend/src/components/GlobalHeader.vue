<template>
  <header id="globalHeader">
    <div class="headerInner">
      <router-link to="/" class="brand" aria-label="返回首页">
        <span class="brandMark">
          <img class="logo" src="../assets/logo.png" :alt="SITE_NAME" />
        </span>
        <span class="brandText">
          <strong>{{ SITE_NAME }}</strong>
          <small>把知识，练成直觉</small>
        </span>
      </router-link>

      <nav class="nav" aria-label="主导航">
        <router-link
          v-for="item in navRoutes"
          :key="item.path"
          :to="item.path"
          class="navItem"
          :class="{ active: isActive(item.path) }"
        >
          {{ item.name }}
        </router-link>

        <a-dropdown
          v-if="adminRoutes.length"
          trigger="hover"
          position="bl"
        >
          <button type="button" class="navItem navMore">
            管理后台
            <icon-down class="caret" />
          </button>
          <template #content>
            <a-doption
              v-for="item in adminRoutes"
              :key="item.path"
              @click="router.push(item.path as string)"
            >
              {{ item.name }}
            </a-doption>
          </template>
        </a-dropdown>
      </nav>

      <div class="actions">
        <template v-if="isLogin">
          <a-button class="createBtn" type="primary" @click="router.push('/add/app/')">
            <template #icon><icon-plus /></template>
            创建应用
          </a-button>
          <a-dropdown trigger="click" position="br">
            <button type="button" class="userChip">
              <a-avatar :size="28" :image-url="loginUserStore.loginUser.userAvatar">
                {{ initial }}
              </a-avatar>
              <span class="userName">{{
                loginUserStore.loginUser.userName ?? "匿名用户"
              }}</span>
              <icon-down class="caret" />
            </button>
            <template #content>
              <a-doption @click="router.push('/answer/my')">我的答题</a-doption>
              <a-doption @click="router.push('/add/app/')">创建应用</a-doption>
              <a-doption @click="router.push('/add/app_ai')">AI 创建应用</a-doption>
              <a-doption v-if="isAdmin" @click="router.push('/admin/app')">
                管理后台
              </a-doption>
              <div class="dropdownDivider" />
              <a-doption class="logoutOption" @click="doLogout">
                <icon-poweroff class="logoutIcon" />
                退出登录
              </a-doption>
            </template>
          </a-dropdown>
        </template>
        <template v-else>
          <a-button class="loginBtn" type="text" @click="goLogin">登录</a-button>
          <a-button type="primary" @click="goRegister">免费注册</a-button>
        </template>

        <button
          type="button"
          class="menuToggle"
          aria-label="打开导航菜单"
          @click="mobileOpen = true"
        >
          <icon-menu />
        </button>
      </div>
    </div>

    <a-drawer
      v-model:visible="mobileOpen"
      placement="right"
      :width="288"
      :footer="false"
      title="导航"
    >
      <nav class="mobileNav">
        <router-link
          v-for="item in navRoutes"
          :key="item.path"
          :to="item.path"
          class="mobileNavItem"
          :class="{ active: isActive(item.path) }"
          @click="mobileOpen = false"
        >
          {{ item.name }}
          <icon-right />
        </router-link>
        <template v-if="adminRoutes.length">
          <p class="mobileGroupTitle">管理后台</p>
          <router-link
            v-for="item in adminRoutes"
            :key="item.path"
            :to="item.path"
            class="mobileNavItem"
            @click="mobileOpen = false"
          >
            {{ item.name }}
            <icon-right />
          </router-link>
        </template>
      </nav>
      <div class="mobileActions">
        <template v-if="isLogin">
          <a-button long type="primary" @click="closeAndGo('/add/app/')">
            创建应用
          </a-button>
          <a-button long @click="closeAndGo('/answer/my')">我的答题</a-button>
          <a-button long status="danger" @click="doLogout">退出登录</a-button>
        </template>
        <template v-else>
          <a-button long type="primary" @click="closeAndGo('/user/login')">
            登录
          </a-button>
          <a-button long @click="closeAndGo('/user/register')">免费注册</a-button>
        </template>
      </div>
    </a-drawer>
  </header>
</template>

<script setup lang="ts">
import { computed, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import {
  IconDown,
  IconMenu,
  IconPlus,
  IconPoweroff,
  IconRight,
} from "@arco-design/web-vue/es/icon";
import { routes } from "@/router/routes";
import { useLoginUserStore } from "@/store/userStore";
import checkAccess from "@/access/checkAccess";
import ACCESS_ENUM from "@/access/accessEnum";
import { SITE_NAME } from "@/constant/site";
import { userLogoutUsingPost } from "@/api/userController";
import message from "@arco-design/web-vue/es/message";

const loginUserStore = useLoginUserStore();
const router = useRouter();
const route = useRoute();
const mobileOpen = ref(false);

const isLogin = computed(() => !!loginUserStore.loginUser.id);
const isAdmin = computed(
  () => loginUserStore.loginUser.userRole === ACCESS_ENUM.ADMIN
);
const initial = computed(() =>
  (loginUserStore.loginUser.userName ?? "U").trim().charAt(0).toUpperCase()
);

const visibleRoutes = computed(() =>
  routes.filter((item) => {
    if (item.meta?.hideInMenu) {
      return false;
    }
    return checkAccess(
      loginUserStore.loginUser,
      item.meta?.access as string
    );
  })
);

// 主导航固定顺序，避免路由表调整影响阅读顺序
const NAV_ORDER = ["/", "/hotspots", "/knowledge", "/search", "/answer/my"];
const navRoutes = computed(() =>
  NAV_ORDER.map((path) => visibleRoutes.value.find((item) => item.path === path)).filter(
    (item) => !!item
  )
);

const adminRoutes = computed(() =>
  visibleRoutes.value.filter((item) => item.path.startsWith("/admin"))
);

const isActive = (path: string) =>
  path === "/" ? route.path === "/" : route.path.startsWith(path);

const goLogin = () => {
  router.push({ path: "/user/login", query: { redirect: route.fullPath } });
};

const goRegister = () => {
  router.push("/user/register");
};

const closeAndGo = (path: string) => {
  mobileOpen.value = false;
  router.push(path);
};

const doLogout = async () => {
  mobileOpen.value = false;
  try {
    await userLogoutUsingPost();
  } catch {
    // 即使请求失败也清理本地登录态
  }
  loginUserStore.setLoginUser({
    userName: "未登录",
    userRole: ACCESS_ENUM.NOT_LOGIN,
  });
  message.success("已退出登录");
  if (route.meta?.access) {
    router.push("/");
  }
};
</script>

<style scoped>
#globalHeader {
  width: 100%;
}

.headerInner {
  display: flex;
  align-items: center;
  gap: 28px;
  height: var(--header-h);
  max-width: 1240px;
  margin: 0 auto;
  padding: 0 24px;
}

.brand {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-shrink: 0;
  text-decoration: none;
  color: var(--ink-1);
}

.brandMark {
  display: grid;
  place-items: center;
  width: 42px;
  height: 42px;
  border-radius: 13px;
  background: linear-gradient(140deg, #fff, #efecff);
  border: 1px solid var(--brand-100);
  box-shadow: 0 6px 16px -8px rgba(90, 72, 240, 0.5);
  transition: transform 0.25s ease, box-shadow 0.25s ease;
}

.brand:hover .brandMark {
  transform: rotate(-6deg) scale(1.04);
  box-shadow: 0 10px 22px -10px rgba(90, 72, 240, 0.65);
}

.logo {
  width: 30px;
  height: 30px;
  object-fit: contain;
}

.brandText {
  display: flex;
  flex-direction: column;
  line-height: 1.25;
}

.brandText strong {
  font-size: 15.5px;
  font-weight: 700;
  letter-spacing: -0.01em;
  white-space: nowrap;
}

.brandText small {
  color: var(--ink-3);
  font-size: 11px;
  letter-spacing: 0.08em;
}

.nav {
  display: flex;
  align-items: center;
  gap: 2px;
  flex: 1;
  min-width: 0;
  overflow: hidden;
}

.navItem {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 8px 14px;
  border: none;
  border-radius: 10px;
  background: transparent;
  color: var(--ink-2);
  font-family: inherit;
  font-size: 14px;
  font-weight: 500;
  white-space: nowrap;
  text-decoration: none;
  cursor: pointer;
  transition: background 0.18s ease, color 0.18s ease;
}

.navItem:hover {
  background: rgba(90, 72, 240, 0.07);
  color: var(--brand-700);
}

.navItem.active {
  background: var(--brand-50);
  color: var(--brand-700);
  font-weight: 600;
}

.navItem.active::after {
  content: "";
  position: absolute;
  left: 50%;
  bottom: 1px;
  width: 16px;
  height: 2px;
  border-radius: 2px;
  background: var(--brand-500);
  transform: translateX(-50%);
}

.caret {
  font-size: 12px;
  opacity: 0.6;
}

.actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}

.createBtn {
  border-radius: 11px;
}

.userChip {
  display: flex;
  align-items: center;
  gap: 9px;
  height: 40px;
  padding: 0 12px 0 6px;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.72);
  color: var(--ink-2);
  font-family: inherit;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: border-color 0.18s ease, background 0.18s ease,
    box-shadow 0.18s ease;
}

.userChip:hover {
  border-color: var(--brand-200);
  background: #fff;
  box-shadow: var(--shadow-sm);
}

.userName {
  max-width: 120px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.loginBtn {
  color: var(--ink-2);
  font-weight: 600;
}

.menuToggle {
  display: none;
  place-items: center;
  width: 40px;
  height: 40px;
  border: 1px solid var(--line);
  border-radius: 11px;
  background: rgba(255, 255, 255, 0.8);
  color: var(--ink-2);
  font-size: 18px;
  cursor: pointer;
}

.dropdownDivider {
  height: 1px;
  margin: 5px 8px;
  background: var(--line);
}

.logoutOption {
  color: var(--danger);
}

.logoutIcon {
  margin-right: 8px;
}

.mobileNav {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.mobileNavItem {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 14px;
  border-radius: 11px;
  color: var(--ink-2);
  text-decoration: none;
  font-size: 14px;
}

.mobileNavItem:hover,
.mobileNavItem.active {
  background: var(--brand-50);
  color: var(--brand-700);
}

.mobileGroupTitle {
  margin: 14px 14px 4px;
  color: var(--ink-4);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.14em;
}

.mobileActions {
  display: grid;
  gap: 8px;
  margin-top: 20px;
  padding-top: 16px;
  border-top: 1px solid var(--line);
}

@media (max-width: 1080px) {
  .nav {
    display: none;
  }

  .headerInner {
    justify-content: space-between;
  }

  .menuToggle {
    display: grid;
  }

  .actions .createBtn,
  .actions .loginBtn {
    display: none;
  }
}

@media (max-width: 640px) {
  .headerInner {
    height: 62px;
    gap: 12px;
    padding: 0 16px;
  }

  .brandText small {
    display: none;
  }

  .brandText strong {
    font-size: 14px;
    max-width: 150px;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .brandMark {
    width: 38px;
    height: 38px;
    border-radius: 12px;
  }

  .logo {
    width: 27px;
    height: 27px;
  }

  .userName {
    display: none;
  }

  .userChip {
    padding: 0 6px;
    width: 40px;
    justify-content: center;
  }

  .userChip .caret {
    display: none;
  }
}
</style>

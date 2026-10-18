<template>
  <div id="basicLayout">
    <a-layout class="shell">
      <a-layout-header class="header">
        <GlobalHeader />
      </a-layout-header>

      <a-layout-content class="contentWrap">
        <main class="content page-wrap">
          <router-view v-slot="{ Component }">
            <transition name="page" mode="out-in">
              <component :is="Component" />
            </transition>
          </router-view>
        </main>
      </a-layout-content>

      <a-layout-footer class="footer">
        <div class="footerInner">
          <div class="footerBrand">
            <span class="footerMark">
              <img src="../assets/logo.png" :alt="SITE_NAME" />
            </span>
            <div>
              <strong>{{ SITE_NAME }}</strong>
              <p>让每一次作答，都留下成长的痕迹。</p>
            </div>
          </div>
          <nav class="footerLinks" aria-label="页脚导航">
            <router-link to="/">应用广场</router-link>
            <router-link to="/hotspots">热点闯关</router-link>
            <router-link to="/knowledge">知识库问答</router-link>
            <router-link to="/search">全站搜索</router-link>
          </nav>
          <p class="copyright">
            © {{ year }} {{ SITE_NAME }} · Code by Ryd
          </p>
        </div>
      </a-layout-footer>
    </a-layout>
  </div>
</template>

<script setup lang="ts">
import GlobalHeader from "@/components/GlobalHeader.vue";
import { SITE_NAME } from "@/constant/site";

const year = new Date().getFullYear();
</script>

<style scoped>
#basicLayout {
  min-height: 100vh;
}

.shell {
  min-height: 100vh;
  background: transparent;
}

.header {
  position: sticky;
  top: 0;
  z-index: 100;
  height: auto;
  padding: 0;
  line-height: normal;
  background: rgba(255, 255, 255, 0.7);
  border-bottom: 1px solid rgba(235, 234, 243, 0.9);
  backdrop-filter: blur(20px) saturate(170%);
  -webkit-backdrop-filter: blur(20px) saturate(170%);
  transition: box-shadow 0.2s ease;
}

.contentWrap {
  flex: 1;
}

.content {
  min-height: calc(100vh - var(--header-h) - 220px);
  padding: 36px 24px 64px;
}

.footer {
  padding: 0;
  background: rgba(255, 255, 255, 0.55);
  border-top: 1px solid var(--line);
  backdrop-filter: blur(12px);
}

.footerInner {
  max-width: var(--content-w);
  margin: 0 auto;
  padding: 34px 24px 28px;
}

.footerBrand {
  display: flex;
  align-items: center;
  gap: 14px;
}

.footerMark {
  display: grid;
  place-items: center;
  width: 44px;
  height: 44px;
  border-radius: 14px;
  background: #fff;
  border: 1px solid var(--line);
  box-shadow: var(--shadow-sm);
}

.footerMark img {
  width: 28px;
  height: 28px;
  object-fit: contain;
}

.footerBrand strong {
  font-size: 15px;
  font-weight: 700;
}

.footerBrand p {
  margin: 2px 0 0;
  color: var(--ink-3);
  font-size: 12.5px;
}

.footerLinks {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 26px;
  margin: 24px 0 20px;
  padding-top: 22px;
  border-top: 1px solid var(--line);
}

.footerLinks a {
  color: var(--ink-2);
  font-size: 13px;
  text-decoration: none;
}

.footerLinks a:hover {
  color: var(--brand-600);
}

.copyright {
  margin: 0;
  color: var(--ink-4);
  font-size: 12px;
}

@media (max-width: 640px) {
  .content {
    padding: 22px 16px 48px;
  }

  .footerInner {
    padding: 26px 16px 22px;
  }
}
</style>

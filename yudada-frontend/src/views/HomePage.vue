<template>
  <div id="homePage" class="homePage">
    <section class="hero">
      <div class="heroCopy">
        <span class="heroBadge">
          <span class="pulseDot" />
          AI 驱动的答题应用平台
        </span>
        <h1>
          把每一次作答，<br />
          <span class="grad-text">变成看得见的成长</span>
        </h1>
        <p class="lead">
          用 AI 把文档、热点和灵感变成题目。创建属于自己的答题应用，或直接加入一场三关知识挑战。
        </p>

        <div class="searchBar">
          <a-input-search
            v-model="searchText"
            class="heroSearch"
            placeholder="搜索应用或题目内容"
            button-text="搜索"
            search-button
            size="large"
            @search="onSearch"
          />
          <div class="quickTags">
            <span>试试</span>
            <button
              v-for="tag in quickTags"
              :key="tag"
              type="button"
              @click="useQuickTag(tag)"
            >
              {{ tag }}
            </button>
          </div>
        </div>

        <dl class="heroStats">
          <div>
            <dt>AI</dt>
            <dd>智能出题</dd>
          </div>
          <div>
            <dt>3 关</dt>
            <dd>热点闯关</dd>
          </div>
          <div>
            <dt>∞</dt>
            <dd>自由练习</dd>
          </div>
        </dl>
      </div>

      <div class="heroVisual" aria-hidden="true">
        <span class="glow g1" />
        <span class="glow g2" />
        <span class="dots" />

        <div class="floatCard cardQuestion">
          <span class="miniLabel">每日一题 · 03</span>
          <p>下面哪个方法属于 HTTP 的幂等方法？</p>
          <ul>
            <li class="picked">
              <i>GET</i>
              <span class="checkMark">✓</span>
            </li>
            <li>POST</li>
            <li>PATCH</li>
          </ul>
        </div>

        <div class="floatCard cardScore">
          <span class="miniLabel">答题结果</span>
          <div class="scoreLine"><b>92</b><span>分</span></div>
          <div class="stars">★★★★★</div>
          <small>超过 87% 的挑战者</small>
        </div>

        <div class="floatCard cardHot">
          <span class="hotEmoji">🔥</span>
          <div>
            <b>热点知识闯关</b>
            <small>3 关 · 9 题 · 约 5 分钟</small>
          </div>
          <span class="hotGo">→</span>
        </div>
      </div>
    </section>

    <router-link to="/hotspots" class="hotspotBanner">
      <span class="bannerIcon">🔥</span>
      <span class="bannerText">
        <span class="eyebrow">今日热点</span>
        <strong>热点知识闯关</strong>
        <span class="bannerSub">读懂新鲜事 · 挑战三关 · 收集通关星级</span>
      </span>
      <span class="bannerTags">
        <i>3 道关卡</i>
        <i>9 个知识点</i>
        <i>答案有出处</i>
      </span>
      <span class="bannerArrow">→</span>
    </router-link>

    <section class="appsSection">
      <header class="sectionHead">
        <div>
          <span class="eyebrow">应用广场</span>
          <h2>精选答题应用</h2>
          <p>挑一个感兴趣的主题，开始今天的练习。</p>
        </div>
        <div class="sectionActions">
          <span v-if="total" class="count">共 {{ total }} 个应用</span>
          <router-link to="/search" class="moreLink">查看全部 <span>→</span></router-link>
        </div>
      </header>

      <div v-if="loading && !dataList.length" class="skeletonGrid">
        <div v-for="i in 4" :key="i" class="skeletonCard">
          <div class="skCover" />
          <div class="skLine" />
          <div class="skLine short" />
        </div>
      </div>

      <a-list
        v-else-if="dataList.length"
        class="appGrid"
        :grid-props="{ gutter: [20, 20], sm: 24, md: 12, lg: 8, xl: 6 }"
        :bordered="false"
        :data="dataList"
        :pagination-props="{
          pageSize: searchParams.pageSize,
          current: searchParams.current,
          total,
        }"
        @page-change="onPageChange"
      >
        <template #item="{ item }">
          <AppCard :app="item" />
        </template>
      </a-list>

      <div v-else class="emptyState">
        <div class="emptyArt">✦</div>
        <h3>这里还空空如也</h3>
        <p>还没有公开的应用，来创建第一个吧。</p>
        <div class="emptyActions">
          <a-button type="primary" @click="goCreate">创建应用</a-button>
          <a-button @click="loadData">刷新看看</a-button>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { ref, watchEffect } from "vue";
import AppCard from "@/components/AppCard.vue";
import API from "@/api";
import { listAppVoByPageUsingPost } from "@/api/appController";
import message from "@arco-design/web-vue/es/message";
import { REVIEW_STATUS_ENUM } from "@/constant/app";
import { useRouter } from "vue-router";
const router = useRouter();

// 初始化搜索条件（不应该被修改）
const initSearchParams = {
  current: 1,
  pageSize: 12,
};

const searchParams = ref<API.AppQueryRequest>({
  ...initSearchParams,
});
const searchText = ref("");
const onSearch = () => {
  const keyword = searchText.value.trim();
  if (keyword) {
    void router.push({ path: "/search", query: { q: keyword } });
    return;
  }
  searchParams.value = {
    ...searchParams.value,
    current: 1,
  };
};

const quickTags = ["Java", "二叉树", "职业兴趣", "AI"];
const useQuickTag = (tag: string) => {
  searchText.value = tag;
  onSearch();
};

const dataList = ref<API.AppVO[]>([]);
const total = ref<number>(0);
const loading = ref(false);

/**
 * 加载数据
 */
const loadData = async () => {
  const params = {
    reviewStatus: REVIEW_STATUS_ENUM.PASS,
    ...searchParams.value,
  };
  loading.value = true;
  try {
    const res = await listAppVoByPageUsingPost(params);
    if (res.data.code === 0) {
      dataList.value = res.data.data?.records || [];
      total.value = res.data.data?.total || 0;
    } else {
      message.error("获取数据失败，" + res.data.message);
    }
  } catch {
    message.error("获取应用失败，请检查网络连接");
  } finally {
    loading.value = false;
  }
};
/**
 * 当分页变化时，改变搜索条件，触发数据加载
 * @param page
 */
const onPageChange = (page: number) => {
  searchParams.value = {
    ...searchParams.value,
    current: page,
  };
};
watchEffect(() => {
  loadData();
});

const goCreate = () => {
  router.push("/add/app/");
};
</script>

<style scoped>
.homePage {
  display: flex;
  flex-direction: column;
  gap: 40px;
}

/* ---------- Hero ---------- */
.hero {
  position: relative;
  display: grid;
  grid-template-columns: minmax(0, 1.06fr) minmax(0, 0.94fr);
  gap: 48px;
  align-items: center;
  padding: 30px 0 16px;
}

.heroCopy {
  position: relative;
  z-index: 1;
  animation: fadeUp 0.6s cubic-bezier(0.2, 0.8, 0.2, 1) both;
}

.heroBadge {
  display: inline-flex;
  align-items: center;
  gap: 9px;
  padding: 6px 14px 6px 10px;
  border: 1px solid var(--brand-100);
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.75);
  color: var(--brand-700);
  font-size: 12.5px;
  font-weight: 600;
  letter-spacing: 0.02em;
  box-shadow: var(--shadow-xs);
  backdrop-filter: blur(8px);
}

.pulseDot {
  position: relative;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--brand-500);
}

.pulseDot::after {
  content: "";
  position: absolute;
  inset: -4px;
  border-radius: 50%;
  border: 1px solid rgba(112, 89, 250, 0.45);
  animation: pulse 2.4s ease-out infinite;
}

@keyframes pulse {
  0% {
    transform: scale(0.6);
    opacity: 0.9;
  }
  70%,
  100% {
    transform: scale(1.5);
    opacity: 0;
  }
}

h1 {
  margin: 22px 0 18px;
  font-size: clamp(34px, 4.4vw, 54px);
  line-height: 1.16;
  letter-spacing: -0.035em;
  font-weight: 800;
}

.lead {
  max-width: 520px;
  margin: 0 0 28px;
  color: var(--ink-2);
  font-size: 15.5px;
  line-height: 1.85;
}

.searchBar {
  max-width: 500px;
}

.heroSearch {
  width: 100%;
}

.heroSearch :deep(.arco-input-wrapper) {
  height: 52px;
  padding-left: 18px;
  border-radius: 14px 0 0 14px;
  background: #fff;
  border: 1px solid var(--line-strong);
  border-right: none;
  box-shadow: var(--shadow-md);
  backdrop-filter: blur(8px);
}

.heroSearch :deep(.arco-input-wrapper.arco-input-focus) {
  border-color: var(--brand-300);
  box-shadow: 0 0 0 4px rgba(90, 72, 240, 0.1), var(--shadow-md);
}

.heroSearch :deep(.arco-input-search-btn) {
  height: 52px;
  padding: 0 26px;
  border-radius: 0 14px 14px 0;
  font-size: 15px;
}

.quickTags {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 14px;
  color: var(--ink-4);
  font-size: 12.5px;
}

.quickTags button {
  padding: 4px 11px;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.7);
  color: var(--ink-2);
  font-family: inherit;
  font-size: 12.5px;
  cursor: pointer;
  transition: all 0.18s ease;
}

.quickTags button:hover {
  border-color: var(--brand-200);
  background: var(--brand-50);
  color: var(--brand-700);
  transform: translateY(-1px);
}

.heroStats {
  display: flex;
  gap: 34px;
  margin: 34px 0 0;
  padding-top: 24px;
  border-top: 1px solid var(--line);
}

.heroStats div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.heroStats dt {
  font-size: 19px;
  font-weight: 800;
  letter-spacing: -0.02em;
  color: var(--brand-600);
}

.heroStats dd {
  margin: 0;
  color: var(--ink-3);
  font-size: 12.5px;
}

/* ---------- Hero 视觉 ---------- */
.heroVisual {
  position: relative;
  height: 400px;
}

.glow {
  position: absolute;
  border-radius: 50%;
  filter: blur(10px);
}

.g1 {
  width: 300px;
  height: 300px;
  top: -20px;
  right: 30px;
  background: radial-gradient(circle, rgba(139, 125, 255, 0.42), transparent 68%);
}

.g2 {
  width: 260px;
  height: 260px;
  bottom: 0;
  left: 10px;
  background: radial-gradient(circle, rgba(79, 209, 189, 0.32), transparent 68%);
}

.dots {
  position: absolute;
  inset: 24px 0 0 12px;
  background-image: radial-gradient(rgba(90, 72, 240, 0.18) 1px, transparent 1px);
  background-size: 20px 20px;
  mask-image: radial-gradient(ellipse at center, #000 30%, transparent 72%);
  -webkit-mask-image: radial-gradient(ellipse at center, #000 30%, transparent 72%);
}

.floatCard {
  position: absolute;
  border: 1px solid rgba(255, 255, 255, 0.8);
  border-radius: 20px;
  background: rgba(255, 255, 255, 0.86);
  box-shadow: var(--shadow-lg);
  backdrop-filter: blur(14px);
}

.cardQuestion {
  top: 12px;
  right: 8px;
  width: 300px;
  padding: 18px 20px;
  transform: rotate(2.5deg);
  animation: floatY 7s ease-in-out infinite;
}

.miniLabel {
  color: var(--ink-4);
  font-size: 10.5px;
  font-weight: 600;
  letter-spacing: 0.16em;
  text-transform: uppercase;
}

.cardQuestion p {
  margin: 10px 0 14px;
  font-size: 13.5px;
  font-weight: 600;
  line-height: 1.65;
  color: var(--ink-1);
}

.cardQuestion ul {
  display: flex;
  flex-direction: column;
  gap: 7px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.cardQuestion li {
  position: relative;
  padding: 7px 12px;
  border: 1px solid var(--line);
  border-radius: 9px;
  color: var(--ink-3);
  font-size: 12px;
}

.cardQuestion li.picked {
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-color: var(--brand-300);
  background: var(--brand-50);
  color: var(--brand-700);
  font-weight: 600;
}

.cardQuestion li i {
  font-style: normal;
}

.checkMark {
  display: grid;
  place-items: center;
  width: 16px;
  height: 16px;
  border-radius: 50%;
  background: var(--brand-500);
  color: #fff;
  font-size: 10px;
}

.cardScore {
  left: -24px;
  top: 208px;
  width: 190px;
  padding: 18px;
  transform: rotate(-3deg);
  animation: floatY 6s ease-in-out infinite 0.8s;
}

.scoreLine {
  display: flex;
  align-items: baseline;
  gap: 4px;
  margin: 6px 0 2px;
}

.scoreLine b {
  font-size: 38px;
  line-height: 1;
  letter-spacing: -0.04em;
  color: var(--brand-600);
}

.scoreLine span {
  color: var(--ink-3);
  font-size: 12px;
}

.stars {
  color: #ffab3d;
  font-size: 14px;
  letter-spacing: 2px;
}

.cardScore small {
  display: block;
  margin-top: 6px;
  color: var(--ink-4);
  font-size: 10.5px;
}

.cardHot {
  right: 34px;
  bottom: 22px;
  display: flex;
  align-items: center;
  gap: 12px;
  width: 268px;
  padding: 15px 18px;
  transform: rotate(1.5deg);
  animation: floatY 7.5s ease-in-out infinite 1.6s;
}

.hotEmoji {
  display: grid;
  place-items: center;
  width: 38px;
  height: 38px;
  border-radius: 12px;
  background: var(--accent-soft);
  font-size: 19px;
}

.cardHot b {
  display: block;
  font-size: 13.5px;
}

.cardHot small {
  display: block;
  margin-top: 2px;
  color: var(--ink-3);
  font-size: 11px;
}

.hotGo {
  margin-left: auto;
  color: var(--brand-500);
  font-size: 17px;
}

/* ---------- 热点横幅 ---------- */
.hotspotBanner {
  position: relative;
  display: flex;
  align-items: center;
  gap: 18px;
  padding: 20px 26px;
  overflow: hidden;
  border: 1px solid #f5ddc9;
  border-radius: var(--radius-lg);
  background:
    radial-gradient(120% 160% at 0% 0%, #fff3e6 0%, transparent 55%),
    linear-gradient(105deg, #fff8f0 0%, #f4fbf8 100%);
  text-decoration: none;
  color: var(--ink-1);
  box-shadow: var(--shadow-sm);
  transition: transform 0.22s ease, box-shadow 0.22s ease;
}

.hotspotBanner:hover {
  transform: translateY(-3px);
  box-shadow: var(--shadow-md);
}

.bannerIcon {
  display: grid;
  place-items: center;
  width: 52px;
  height: 52px;
  flex-shrink: 0;
  border-radius: 16px;
  background: #fff;
  border: 1px solid #f7e3d0;
  font-size: 24px;
  box-shadow: 0 8px 18px -12px rgba(224, 122, 63, 0.8);
}

.bannerText {
  display: flex;
  flex-direction: column;
  gap: 1px;
  min-width: 0;
}

.bannerText .eyebrow {
  color: #c4713a;
  font-size: 10.5px;
}

.bannerText strong {
  font-size: 17px;
  font-weight: 700;
  letter-spacing: -0.01em;
}

.bannerSub {
  color: #8a7361;
  font-size: 12.5px;
}

.bannerTags {
  display: flex;
  gap: 8px;
  margin-left: auto;
  flex-wrap: wrap;
}

.bannerTags i {
  padding: 4px 11px;
  border: 1px solid rgba(224, 122, 63, 0.22);
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.6);
  color: #9a6a48;
  font-size: 11.5px;
  font-style: normal;
  white-space: nowrap;
}

.bannerArrow {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  flex-shrink: 0;
  border-radius: 50%;
  background: #fff;
  color: #c4713a;
  font-size: 15px;
  transition: transform 0.22s ease;
}

.hotspotBanner:hover .bannerArrow {
  transform: translateX(4px);
}

/* ---------- 应用列表 ---------- */
.appsSection {
  min-height: 200px;
}

.sectionHead {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 20px;
  flex-wrap: wrap;
  margin-bottom: 22px;
}

.sectionHead h2 {
  margin: 4px 0 0;
  font-size: 26px;
  letter-spacing: -0.03em;
}

.sectionHead p {
  margin: 6px 0 0;
  color: var(--ink-3);
  font-size: 13.5px;
}

.sectionActions {
  display: flex;
  align-items: center;
  gap: 16px;
}

.count {
  color: var(--ink-4);
  font-size: 12.5px;
}

.moreLink {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--brand-600);
  font-size: 13px;
  font-weight: 600;
  text-decoration: none;
}

.moreLink span {
  transition: transform 0.18s ease;
}

.moreLink:hover span {
  transform: translateX(3px);
}

.appGrid :deep(.arco-list-item) {
  display: flex;
}

.appGrid :deep(.arco-list-item) > * {
  width: 100%;
}

.appGrid :deep(.arco-list-pagination) {
  float: none;
  display: flex;
  justify-content: center;
  margin-top: 30px;
}

.appGrid :deep(.arco-list-pagination::after) {
  display: none;
}

/* 骨架屏 */
.skeletonGrid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 20px;
}

.skeletonCard {
  padding: 0 0 18px;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  background: rgba(255, 255, 255, 0.7);
}

.skCover,
.skLine {
  background: linear-gradient(90deg, #eeedf7 25%, #f7f6fc 37%, #eeedf7 63%);
  background-size: 400% 100%;
  animation: shimmer 1.5s ease infinite;
}

.skCover {
  height: 160px;
}

.skLine {
  height: 12px;
  margin: 16px 18px 0;
  border-radius: 6px;
}

.skLine.short {
  width: 55%;
}

@keyframes shimmer {
  0% {
    background-position: 100% 0;
  }
  100% {
    background-position: 0 0;
  }
}

/* 空状态 */
.emptyState {
  padding: 64px 24px;
  border: 1px dashed var(--line-strong);
  border-radius: var(--radius-lg);
  background: rgba(255, 255, 255, 0.55);
  text-align: center;
}

.emptyArt {
  display: grid;
  place-items: center;
  width: 64px;
  height: 64px;
  margin: 0 auto 16px;
  border-radius: 20px;
  background: linear-gradient(140deg, var(--brand-100), #e6f8f4);
  color: var(--brand-500);
  font-size: 26px;
}

.emptyState h3 {
  margin: 0 0 6px;
  font-size: 18px;
}

.emptyState p {
  margin: 0 0 20px;
  color: var(--ink-3);
  font-size: 13.5px;
}

.emptyActions {
  display: flex;
  justify-content: center;
  gap: 10px;
}

/* ---------- 响应式 ---------- */
@media (max-width: 1024px) {
  .hero {
    grid-template-columns: 1fr;
    gap: 8px;
    padding-top: 12px;
  }

  .heroVisual {
    display: none;
  }

  .skeletonGrid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 760px) {
  .homePage {
    gap: 30px;
  }

  h1 {
    font-size: 33px;
  }

  .heroStats {
    gap: 26px;
  }

  .hotspotBanner {
    flex-wrap: wrap;
    padding: 18px;
    gap: 14px;
  }

  .bannerTags {
    display: none;
  }

  .bannerArrow {
    margin-left: auto;
  }

  .skeletonGrid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>

<template>
  <main class="siteSearch">
    <header class="searchHeading">
      <span class="eyebrow">发现适合你的练习</span>
      <h1>全站搜索</h1>
      <p>搜索应用、题目或热点知识专题，找到想练习的内容。</p>
      <a-input-search
        v-model="keyword"
        placeholder="试试 Java、二叉树、职业兴趣…"
        button-text="搜索"
        search-button
        size="large"
        :max-length="80"
        @search="submit"
      />
      <a-radio-group
        v-model="scope"
        type="button"
        class="scopeTabs"
        @change="changeScope"
      >
        <a-radio value="all">全部</a-radio>
        <a-radio value="app">应用</a-radio>
        <a-radio value="question">题目</a-radio>
        <a-radio value="hotspot">热点专题</a-radio>
      </a-radio-group>
    </header>
    <p v-if="searched && !error && scope !== 'hotspot'" class="resultSummary" aria-live="polite">
      “{{ activeText }}” · {{ totalExact ? "共" : "约" }} {{ total }} 个应用
      <span v-if="loading"> · 搜索中…</span>
    </p>
    <a-alert v-if="error" type="error" class="searchError"
      >{{ error }}
      <template #action
        ><a-button size="small" @click="startSearch"
          >重新搜索</a-button
        ></template
      >
    </a-alert>
    <section v-if="searched && (scope === 'all' || scope === 'hotspot')" class="hotMatches">
      <h2>相关热点专题 <small v-if="hotLoading">搜索中…</small></h2>
      <a-alert v-if="hotError" type="warning">{{ hotError }}</a-alert>
      <div v-if="hotRecords.length" class="resultGrid"><article v-for="topic in hotRecords" :key="topic.id" class="searchCard"><router-link :to="`/hotspot/${topic.id}`" class="appLink"><div><h2>{{ topic.title }}</h2><p>{{ topic.summary }}</p></div></router-link><footer><span>{{ topic.category }} · {{ topic.eventDate }} · 3 关 9 题</span><router-link :to="`/hotspot/${topic.id}`">去闯关 →</router-link></footer></article></div>
      <p v-else-if="!hotLoading && !hotError">没有匹配的已发布专题。</p>
      <router-link v-if="hotRecords.length" :to="{ path: '/hotspots', query: { keyword: activeText } }">查看全部相关专题 →</router-link>
    </section>
    <a-spin v-if="scope !== 'hotspot'" :loading="loading && !records.length" class="searchResults">
      <section v-if="records.length" class="resultGrid" aria-label="搜索结果">
        <article v-for="item in records" :key="item.app.id" class="searchCard">
          <router-link :to="`/app/detail/${item.app.id}`" class="appLink">
            <img
              v-if="item.app.appIcon"
              :src="item.app.appIcon"
              alt=""
              class="appIcon"
            />
            <div>
              <h2>{{ item.app.appName }}</h2>
              <p>{{ item.app.appDesc }}</p>
            </div>
          </router-link>
          <div class="matchTags">
            <a-tag
              v-if="item.matchedIn.includes('app')"
              size="small"
              color="blue"
              >应用匹配</a-tag
            >
            <a-tag
              v-if="item.matchedIn.includes('question')"
              size="small"
              color="green"
              >题目匹配</a-tag
            >
          </div>
          <div
            v-if="item.matchedIn.includes('question')"
            class="questionMatches"
          >
            <span class="snippetLabel">相关题目</span>
            <p v-for="(snippet, index) in item.questionSnippets" :key="index">
              {{ snippet }}
            </p>
            <p v-if="!item.questionSnippets.length">
              该应用的题目内容与搜索词匹配
            </p>
          </div>
          <footer>
            <span>{{ item.app.user?.userName || "匿名用户" }}</span>
            <router-link :to="`/app/detail/${item.app.id}`"
              >查看应用 →</router-link
            >
          </footer>
        </article>
      </section>
      <a-empty
        v-else-if="!loading"
        :description="
          searched
            ? '暂无匹配应用，试试更短的关键词或切换搜索范围'
            : '输入关键词，搜索应用和题目'
        "
      />
    </a-spin>
    <div v-if="hasMore && !error" class="loadMore">
      <a-button :loading="loading" @click="loadMore">加载更多</a-button>
      <small>搜索结果保留 2 分钟，过期后请重新搜索。</small>
    </div>
  </main>
</template>

<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from "vue";
import { useRoute, useRouter } from "vue-router";
import { hotTopics, HotCard } from "@/api/hotspotController";
import {
  closeSearch,
  searchApps,
  SearchItem,
  SearchScope,
} from "@/api/searchController";

const route = useRoute(),
  router = useRouter();
const keyword = ref(""),
  scope = ref<SearchScope | "hotspot">("all"),
  activeText = ref("");
const records = ref<SearchItem[]>([]),
  loading = ref(false),
  error = ref("");
const hotRecords = ref<HotCard[]>([]), hotLoading = ref(false), hotError = ref("");
const searched = ref(false),
  total = ref(0),
  totalExact = ref(true),
  hasMore = ref(false);
let cursor: string | undefined,
  generation = 0,
  disposed = false;
const release = (token?: string) => {
  if (token) void closeSearch(token).catch(() => {});
};

async function fetchPage(append: boolean) {
  if (scope.value === "hotspot") return;
  const run = generation;
  loading.value = true;
  error.value = "";
  try {
    const res = await searchApps({
      searchText: activeText.value,
      scope: scope.value,
      pageSize: 12,
      cursor: append ? cursor : undefined,
    });
    if (disposed || run !== generation) {
      release(res.data.data?.nextCursor);
      return;
    }
    if (res.data.code !== 0 || !res.data.data)
      throw new Error(res.data.message || "搜索失败");
    const data = res.data.data;
    const seen = new Set(
      (append ? records.value : []).map((item) => String(item.app.id))
    );
    const next = data.records.filter((item) => {
      const id = String(item.app.id);
      if (seen.has(id)) return false;
      seen.add(id);
      return true;
    });
    records.value = append ? [...records.value, ...next] : next;
    total.value = Number(data.total) || 0;
    totalExact.value = data.totalExact;
    cursor = data.nextCursor;
    hasMore.value = data.hasMore && !!cursor;
  } catch (failure) {
    if (!disposed && run === generation) {
      error.value =
        failure instanceof Error ? failure.message : "搜索暂不可用，请重新搜索";
      release(cursor);
      cursor = undefined;
      hasMore.value = false;
    }
  } finally {
    if (run === generation && !disposed) loading.value = false;
  }
}

async function startSearch() {
  generation++;
  release(cursor);
  cursor = undefined;
  records.value = [];
  hotRecords.value = []; hotError.value = ""; hotLoading.value = false;
  total.value = 0;
  totalExact.value = true;
  hasMore.value = false;
  error.value = "";
  loading.value = false;
  activeText.value = keyword.value.trim();
  searched.value = !!activeText.value;
  if (!activeText.value) return;
  if (activeText.value.length > 80) {
    error.value = "搜索内容最多 80 个字符";
    return;
  }
  if (scope.value === "all" || scope.value === "hotspot") void findHotspots(generation);
  await fetchPage(false);
}
async function findHotspots(run: number) {
  hotLoading.value = true;
  try { const result = await hotTopics(1, activeText.value); if (!disposed && run === generation) hotRecords.value = result; }
  catch (e) { if (!disposed && run === generation) hotError.value = e instanceof Error ? e.message : "热点搜索暂不可用"; }
  finally { if (!disposed && run === generation) hotLoading.value = false; }
}
function submit() {
  const q = keyword.value.trim();
  if (q === route.query.q && scope.value === (route.query.scope || "all")) {
    void startSearch();
    return;
  }
  void router.push({ path: "/search", query: { q, scope: scope.value } });
}
function changeScope() {
  submit();
}
async function loadMore() {
  if (!loading.value && hasMore.value && cursor) await fetchPage(true);
}
watch(
  () => [route.query.q, route.query.scope],
  () => {
    keyword.value = typeof route.query.q === "string" ? route.query.q : "";
    scope.value = ["app", "question", "hotspot"].includes(String(route.query.scope))
      ? (route.query.scope as SearchScope | "hotspot")
      : "all";
    void startSearch();
  },
  { immediate: true }
);
onBeforeUnmount(() => {
  disposed = true;
  generation++;
  release(cursor);
});
</script>

<style scoped>
.hotMatches{margin:24px 0 30px}.hotMatches>h2{font-size:18px}.hotMatches>p,.hotMatches small{font-size:13px;color:#888}
.siteSearch {
  max-width: 1100px;
  margin: 12px auto 48px;
}
.searchHeading {
  max-width: 720px;
  margin: 0 auto 28px;
  text-align: center;
}
.eyebrow {
  color: rgb(var(--primary-6));
  font-size: 13px;
  letter-spacing: 2px;
}
h1 {
  font-size: 30px;
  margin: 10px 0;
}
.searchHeading p {
  color: var(--color-text-3);
  margin-bottom: 22px;
  line-height: 1.7;
}
.scopeTabs {
  margin-top: 18px;
}
.resultSummary {
  color: var(--color-text-3);
  margin: 20px 0;
}
.searchResults {
  display: block;
  width: 100%;
  min-height: 180px;
}
.resultGrid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 18px;
}
.searchCard {
  border: 1px solid var(--color-border-2);
  border-radius: 12px;
  background: var(--color-bg-2);
  padding: 22px;
}
.appLink {
  display: flex;
  gap: 16px;
  text-decoration: none;
  color: var(--color-text-1);
}
.appIcon {
  width: 60px;
  height: 60px;
  border-radius: 12px;
  object-fit: cover;
  flex-shrink: 0;
}
.appLink h2 {
  margin: 0 0 8px;
  font-size: 18px;
  line-height: 1.5;
}
.appLink p {
  margin: 0;
  color: var(--color-text-3);
  font-size: 13px;
  line-height: 1.8;
  overflow-wrap: anywhere;
}
.matchTags {
  display: flex;
  gap: 8px;
  margin-top: 16px;
}
.questionMatches {
  margin-top: 16px;
  background: var(--color-fill-1);
  border-radius: 6px;
  padding: 12px;
}
.snippetLabel {
  font-size: 12px;
  color: var(--color-text-3);
}
.questionMatches p {
  margin: 7px 0 0;
  font-size: 13px;
  line-height: 1.7;
  overflow-wrap: anywhere;
}
footer {
  display: flex;
  justify-content: space-between;
  margin-top: 20px;
  font-size: 12px;
  color: var(--color-text-3);
}
footer a {
  color: rgb(var(--primary-6));
  text-decoration: none;
}
.loadMore {
  text-align: center;
  margin-top: 28px;
}
.loadMore small {
  display: block;
  color: var(--color-text-3);
  margin-top: 12px;
}
.searchError {
  margin-bottom: 20px;
}
@media (max-width: 700px) {
  .resultGrid {
    grid-template-columns: 1fr;
  }
  .searchCard {
    padding: 16px;
  }
}

/* ---------- 视觉统一：搜索页 ---------- */
.siteSearch {
  animation: fadeUp 0.35s ease both;
}
.searchHeading {
  max-width: 820px;
  padding: 34px 36px 30px;
  border: 1px solid var(--line);
  border-radius: 24px;
  background:
    radial-gradient(80% 120% at 0% 0%, rgba(139, 125, 255, 0.16), transparent 58%),
    radial-gradient(70% 100% at 100% 100%, rgba(79, 209, 189, 0.12), transparent 60%),
    rgba(255, 255, 255, 0.86);
  box-shadow: var(--shadow-md);
  backdrop-filter: blur(8px);
}
.eyebrow {
  color: var(--brand-600);
  font-weight: 600;
  letter-spacing: 0.16em;
  text-transform: uppercase;
}
.searchHeading h1 {
  margin: 10px 0 10px;
  font-size: clamp(28px, 3.6vw, 38px);
  letter-spacing: -0.035em;
}
.searchHeading p {
  color: var(--ink-3);
  margin-bottom: 22px;
  line-height: 1.8;
}
.searchHeading :deep(.arco-input-wrapper) {
  height: 48px;
  border-radius: 13px 0 0 13px;
  background: #fff;
}
.searchHeading :deep(.arco-input-search-btn) {
  height: 48px;
  padding: 0 22px;
  border-radius: 0 13px 13px 0;
}
.scopeTabs {
  margin-top: 18px;
}
.scopeTabs :deep(.arco-radio-group-button) {
  padding: 4px;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.8);
}
.scopeTabs :deep(.arco-radio-button) {
  border-radius: 999px;
  font-size: 12.5px;
}
.resultSummary {
  margin: 22px 0 16px;
  font-size: 13px;
}
.hotMatches {
  padding: 22px;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  background: rgba(255, 255, 255, 0.7);
}
.hotMatches > h2 {
  margin-top: 0;
  font-size: 17px;
}
.hotMatches > a {
  display: inline-block;
  margin-top: 16px;
  font-size: 13px;
  font-weight: 600;
  text-decoration: none;
}
.searchCard {
  border-radius: var(--radius-lg);
  background: rgba(255, 255, 255, 0.94);
  box-shadow: var(--shadow-sm);
  transition: transform 0.22s ease, box-shadow 0.22s ease, border-color 0.22s ease;
}
.searchCard:hover {
  transform: translateY(-3px);
  border-color: var(--brand-200);
  box-shadow: var(--shadow-md);
}
.searchCard h2 {
  letter-spacing: -0.01em;
}
.appIcon {
  border: 1px solid var(--line);
  background: var(--brand-50);
}
.questionMatches {
  border-radius: var(--radius-sm);
}
</style>

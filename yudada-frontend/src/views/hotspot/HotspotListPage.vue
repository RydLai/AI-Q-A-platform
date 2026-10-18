<template>
  <main class="hot-page">
    <header class="hero">
      <span class="eyebrow">把今天的新鲜事，变成自己的知识</span>
      <h1>热点知识闯关<span>每天，多懂一点。</span></h1>
      <p>读懂发生了什么，发现背后的知识，再挑战容易混淆的细节。</p>
      <div class="hero-tags"><span>3 道关卡</span><span>9 个知识点</span><span>答案有出处</span></div>
    </header>
    <section class="toolbar">
      <h2>发现专题</h2>
      <a-input-search v-model="keyword" placeholder="搜索专题或题目" search-button button-text="搜索" :max-length="80" style="max-width: 380px" @search="search" />
    </section>
    <a-alert v-if="error" type="error">{{ error }} <a-button size="mini" @click="load">重试</a-button></a-alert>
    <a-spin :loading="loading" style="display:block;min-height:180px">
      <div class="topic-grid">
        <article v-for="(item, index) in topics" :key="item.id" class="topic-card">
          <div class="card-top"><a-tag :color="item.category === 'AI' ? 'arcoblue' : 'orange'">{{ item.category }}</a-tag><time>{{ item.eventDate }}</time></div>
          <div class="topic-number">{{ String((page - 1) * 12 + index + 1).padStart(2, '0') }}</div>
          <h3>{{ item.title }}</h3><p>{{ item.summary }}</p>
          <footer><span>3 关 · 9 题 · 约 5 分钟</span><router-link :to="`/hotspot/${item.id}`">开始 / 继续 →</router-link></footer>
        </article>
      </div>
      <a-empty v-if="!loading && !topics.length && !error" description="还没有匹配的专题，稍后再来看看" />
    </a-spin>
    <nav class="pagination"><a-button :disabled="loading || page === 1" @click="changePage(-1)">上一页</a-button><span>第 {{ page }} 页</span><a-button :disabled="loading || topics.length < 12" @click="changePage(1)">下一页</a-button></nav>
    <aside class="rules">每关答对至少 2 题解锁下一关。提交后查看解析和证据，完成三关收集通关星级。</aside>
  </main>
</template>
<script setup lang="ts">
import { onMounted, ref } from "vue";
import { useRoute } from "vue-router";
import { hotTopics, HotCard } from "@/api/hotspotController";
const route = useRoute();
const topics = ref<HotCard[]>([]), keyword = ref(typeof route.query.keyword === "string" ? route.query.keyword : ""), loading = ref(false), error = ref(""), page = ref(1);
let run = 0;
async function load() {
  const id = ++run; loading.value = true; error.value = "";
  try { const result = await hotTopics(page.value, keyword.value.trim()); if (id === run) topics.value = result; }
  catch (e) { if (id === run) { topics.value = []; error.value = e instanceof Error ? e.message : "专题加载失败"; } }
  finally { if (id === run) loading.value = false; }
}
function search() { page.value = 1; void load(); }
function changePage(delta: number) { page.value += delta; void load(); }
onMounted(load);
</script>
<style scoped>
.hot-page{max-width:1100px;margin:18px auto 50px}.hero{padding:42px;border-radius:20px;background:linear-gradient(120deg,#fff1e7,#fff9f0 60%,#eef8f5);border:1px solid #f3e1d0}.eyebrow{font-size:13px;color:#a45b33;letter-spacing:2px}h1{font-size:38px;margin:16px 0;color:#352b24}h1 span{display:block;font-size:24px;font-weight:400;margin-top:8px}.hero p{color:#756354;line-height:1.8}.hero-tags{display:flex;gap:12px;margin-top:24px}.hero-tags span{padding:6px 12px;border:1px solid #e8d8ca;border-radius:20px;font-size:12px}.toolbar{display:flex;justify-content:space-between;gap:20px;align-items:center;margin:30px 0 20px}.toolbar h2{white-space:nowrap;font-size:21px}.topic-grid{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:18px}.topic-card{padding:24px;background:white;border:1px solid #e9e6e1;border-radius:14px;display:flex;flex-direction:column}.card-top{display:flex;justify-content:space-between;align-items:center}.card-top time{font-size:12px;color:#888}.topic-number{font-size:36px;font-weight:700;color:#eee6db;margin-top:20px}.topic-card h3{font-size:19px;line-height:1.6;margin:8px 0}.topic-card p{color:#777;line-height:1.8;flex:1;white-space:pre-wrap;overflow-wrap:anywhere}.topic-card footer{display:flex;justify-content:space-between;gap:10px;align-items:center;border-top:1px solid #f1eeea;padding-top:18px;margin-top:12px;font-size:12px}.topic-card footer span{color:#888}.topic-card a{color:#bc652c;text-decoration:none;white-space:nowrap}.pagination{display:flex;justify-content:center;align-items:center;gap:16px;margin-top:28px}.rules{margin-top:26px;color:#888;text-align:center;font-size:13px}@media(max-width:850px){.topic-grid{grid-template-columns:repeat(2,minmax(0,1fr))}}@media(max-width:560px){.hero{padding:26px}h1{font-size:30px}.topic-grid{grid-template-columns:1fr}.toolbar{flex-wrap:wrap}}

/* ---------- 视觉统一：热点列表 ---------- */
.hot-page{animation:fadeUp .35s ease both}
.hero{position:relative;padding:44px;border-radius:28px;overflow:hidden;background:
  radial-gradient(70% 120% at 100% 0%, rgba(255, 172, 103, .26), transparent 60%),
  radial-gradient(60% 100% at 0% 100%, rgba(79, 209, 189, .16), transparent 62%),
  linear-gradient(120deg,#fff8f0,#fffdf9 55%,#f3fbf8);
  border:1px solid #f4e2d2;box-shadow:var(--shadow-md)}
.hero::after{content:"";position:absolute;right:-70px;top:-90px;width:280px;height:280px;border-radius:50%;border:1px solid rgba(224,122,63,.18);pointer-events:none}
.hero .eyebrow{color:#c4713a;font-weight:700}
.hero h1{margin:14px 0 12px;font-size:clamp(30px,4vw,42px);letter-spacing:-.035em;color:#2e2620}
.hero h1 span{font-size:clamp(18px,2vw,23px);font-weight:500;margin-top:10px;color:#8a7361}
.hero p{color:#826d5c;font-size:14px;line-height:1.9;max-width:600px}
.hero-tags span{padding:6px 13px;border:1px solid rgba(224,122,63,.22);border-radius:999px;background:rgba(255,255,255,.7);font-size:11.5px;color:#96633f}
.toolbar h2{font-size:23px;letter-spacing:-.02em}
.topic-grid{gap:20px}
.topic-card{position:relative;padding:24px;border:1px solid var(--line);border-radius:18px;background:rgba(255,255,255,.94);box-shadow:var(--shadow-sm);transition:transform .22s ease,box-shadow .22s ease,border-color .22s ease}
.topic-card:hover{transform:translateY(-5px);border-color:#ecd3bf;box-shadow:var(--shadow-lg)}
.topic-number{font-size:34px;color:#f1e7db;letter-spacing:-.03em}
.topic-card h3{letter-spacing:-.02em;color:#2e2620}
.topic-card p{color:#7d7064}
.topic-card footer span{color:#9a8b7c}
.topic-card a{font-weight:600}
.pagination{gap:18px}
.rules{margin-top:30px;padding:14px;border:1px dashed #e9dccd;border-radius:14px;background:rgba(255,255,255,.55);line-height:1.8}
</style>

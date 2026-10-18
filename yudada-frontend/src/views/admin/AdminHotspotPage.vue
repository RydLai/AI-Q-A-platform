<template>
  <main class="admin-hot">
    <header><div><h1>热点专题管理</h1><p>选取来源 → 生成或编辑题目 → 核对证据 → 发布闯关</p></div><a-space><a-button @click="newTopic">新建草稿</a-button><a-button @click="loadDemo">载入演示资料</a-button><a-button :loading="refreshing" @click="refresh">刷新</a-button></a-space></header>
    <a-alert>搜索、抓取和生成均需逐次确认。用户闯关不调用模型；任务失败不会自动重试。生成内容需要人工审核后发布。</a-alert>
    <section v-if="budget" class="budget"><span>{{ budget.day }} · 今日获批 {{ budget.calls }} / {{ budget.maxCalls }} 次</span><span>Token 已预留 {{ budget.reservedTokens }} / {{ budget.maxTokens }}</span><span>{{ budget.enabled ? '付费功能可用' : '付费功能已关闭' }}</span></section>
    <div class="admin-grid">
      <aside class="topic-list"><h2>最近专题</h2><a-empty v-if="!topics.length" description="还没有草稿" /><button v-for="item in topics" :key="item.id" :class="{ selected: editor?.id === item.id }" @click="select(item)"><b>{{ item.content.title }}</b><span>{{ statusName(item.status) }} · 发布版本 {{ item.publishedVersion }}</span></button></aside>
      <section class="editor">
        <div class="edit-heading"><h2>{{ editor ? '编辑草稿' : '新建专题' }}</h2><a-space><a-button :loading="saving" :disabled="busy" @click="save">保存草稿</a-button><a-button type="primary" :disabled="busy || content.questions.length !== 9" @click="reviewOpen = true">审核发布</a-button><a-popconfirm v-if="editor?.status === 'PUBLISHED'" content="下架后用户将无法继续访问该专题，确认下架？" @ok="offline"><a-button status="danger" :disabled="busy">下架</a-button></a-popconfirm></a-space></div>
        <a-form layout="vertical">
          <a-form-item label="专题标题"><a-input v-model="content.title" :max-length="120" placeholder="一个值得弄懂的热点" /></a-form-item>
          <a-form-item label="简介"><a-textarea v-model="content.summary" :max-length="500" :auto-size="{ minRows: 2, maxRows: 5 }" /></a-form-item>
          <div class="inline-fields"><a-form-item label="分类"><a-select v-model="content.category" :options="['AI', '科技', '科普']" /></a-form-item><a-form-item label="专题日期（北京时间）"><a-input v-model="content.eventDate" placeholder="YYYY-MM-DD" /></a-form-item></div>
        </a-form>
        <div class="section-title"><h3>来源资料 · {{ sourceChars }} / 12000 字符</h3><a-button size="small" :disabled="content.sources.length >= 5 || busy" @click="addSource">手动添加</a-button></div>
        <p class="hint">优先选择官方公告和可信报道。正文是出题依据；来源变化后应重新核对题目。抓取正文最多保留前 12000 字符；删除来源会清空关联题目。</p>
        <article v-for="(source, index) in content.sources" :key="index" class="source-editor">
          <div class="section-title"><strong>来源 {{ source.number }}</strong><a-popconfirm content="删除来源并清空当前题目？" @ok="removeSource(index)"><a-button size="mini" status="danger">删除</a-button></a-popconfirm></div>
          <a-input v-model="source.title" placeholder="来源标题" :max-length="200" /><a-input v-model="source.url" placeholder="公开 HTTPS 来源链接" :max-length="2048" /><a-input v-model="source.publishedAt" placeholder="来源发布日期（未知可留空）" :max-length="40" />
          <a-textarea v-model="source.text" placeholder="粘贴正文，或从下方抓取结果导入" :max-length="12000" :auto-size="{ minRows: 4, maxRows: 12 }" show-word-limit />
        </article>
        <details class="online"><summary>搜索并读取在线资料（付费操作）</summary>
          <div class="online-input"><a-input v-model="query" placeholder="主题 + 官方站点，例如 site:example.org" :max-length="128" /><a-button :disabled="busy || !query.trim() || !budget?.enabled" @click="prepare('SEARCH')">搜索资料</a-button></div>
          <article v-for="item in searchResults" :key="item.url" class="search-result"><a :href="item.url" target="_blank" rel="noopener noreferrer">{{ item.title }}</a><p>{{ item.summary }}</p><small>{{ item.publishedAt || '发布时间未知' }}</small><a-button size="small" :disabled="busy || !budget?.enabled" @click="prepare('FETCH', item.url)">读取正文</a-button></article>
          <div class="online-input"><a-input v-model="fetchUrl" placeholder="或填写需要读取的 HTTPS 链接" /><a-button :disabled="busy || !fetchUrl.trim() || !budget?.enabled" @click="prepare('FETCH', fetchUrl)">读取链接</a-button></div>
        </details>
        <div class="section-title"><h3>关卡题目 · {{ content.questions.length }} / 9</h3><a-space><a-popconfirm content="清空草稿题目？已发布版本不会改变。" @ok="content.questions = []"><a-button size="small" :disabled="busy || !content.questions.length">清空题目</a-button></a-popconfirm><a-button :disabled="busy || !content.sources.length || !budget?.enabled" @click="prepare('GENERATE')">生成三关题目</a-button></a-space></div>
        <a-empty v-if="!content.questions.length" description="先保存来源，再生成九道题；也可通过 JSON 导入手工题目" />
        <details v-for="(q, index) in content.questions" :key="index" class="question-editor"><summary>第 {{ q.stage }} 关 · 第 {{ index % 3 + 1 }} 题：{{ q.title }}</summary>
          <label>题干<a-textarea v-model="q.title" :max-length="2048" /></label>
          <div v-for="option in q.options" :key="option.key" class="option-editor"><b>{{ option.key }}</b><a-input v-model="option.value" :max-length="1000" /><a-radio :model-value="option.score === 1" @change="setCorrect(q, option.key)">正确答案</a-radio></div>
          <label>解析<a-textarea v-model="q.explanation" :max-length="1500" /></label><label>证据原文<a-textarea v-model="q.evidence" :max-length="2000" /></label>
          <p>引用来源：{{ q.citations.join('、') }}。正确选项和证据必须逐字来自对应资料。</p>
        </details>
        <details class="json-editor"><summary>手工导入 / 编辑题目 JSON</summary><p class="hint">九题按关卡顺序排列，每题包含 stage、title、options、explanation、citations、evidence。导入后仍须保存并通过证据校验。</p><a-button size="small" @click="questionJson = JSON.stringify(content.questions, null, 2)">读取当前题目</a-button><a-textarea v-model="questionJson" :auto-size="{ minRows: 6, maxRows: 20 }" /><a-button size="small" @click="importJson">应用 JSON</a-button></details>
      </section>
    </div>
    <section class="call-log"><div class="section-title"><h2>最近调用记录</h2><a-button size="small" @click="refreshCalls">刷新记录</a-button></div><p class="hint">Token 预留是保守额度，失败和取消后不释放；未知用量显示“未返回”。金额按公开高峰非缓存单价估算，优惠及实际扣款以供应商账单为准。</p>
      <a-empty v-if="!calls.length" description="没有付费调用记录" />
      <article v-for="call in calls" :key="call.id" class="call-item"><div><b>{{ kindName(call.kind) }} · {{ call.status }}</b><small>{{ call.createTime }} · {{ call.model }} · {{ call.id.slice(0, 8) }}</small><p>输入 {{ call.inputTokens ?? '未返回' }} / 输出 {{ call.outputTokens ?? '未返回' }} Tokens · 预留 {{ call.reservedTokens }} · 估算 ¥{{ call.estimatedFee == null ? '未知' : Number(call.estimatedFee).toFixed(4) }}</p><p v-if="call.errorMessage" class="error">{{ call.errorMessage }}</p></div><a-space><a-button v-if="call.status === 'QUEUED'" size="small" @click="cancel(call.id)">取消</a-button><a-button v-if="call.status === 'SUCCESS'" size="small" @click="useResult(call)">{{ call.kind === 'SEARCH' ? '查看结果' : call.kind === 'FETCH' ? '导入来源' : '查看生成结果' }}</a-button></a-space></article>
    </section>
    <a-modal v-model:visible="confirmOpen" title="确认本次付费调用" :footer="false" :mask-closable="false">
      <p>操作：{{ kindName(operation.kind) }}</p><p>本次最多调用 1 次接口，无自动重试。搜索 / 抓取成功请求按 ¥0.005 / 次估算；生成按实际 Token 计费，并预留输入和输出额度。</p><p v-if="operation.kind === 'GENERATE'">生成结果保存为草稿，不会自动发布。接口或校验失败也可能产生费用。</p>
      <a-checkbox v-model="approved">我确认执行本次付费调用</a-checkbox><div class="modal-actions"><a-button @click="confirmOpen = false">取消</a-button><a-button type="primary" :disabled="!approved" :loading="queuing" @click="queue">确认执行</a-button></div>
    </a-modal>
    <a-modal v-model:visible="reviewOpen" title="审核并发布" :footer="false"><p>请确认九题的事实、正确答案、解析及来源均已人工核对，来源冲突已处理。发布后新挑战使用新版本，已开始的挑战保留旧版本。</p><a-checkbox v-model="reviewed">我已核对资料、九道题及其证据</a-checkbox><div class="modal-actions"><a-button @click="reviewOpen = false">返回检查</a-button><a-button type="primary" :disabled="!reviewed || busy" @click="publish">保存并发布</a-button></div></a-modal>
  </main>
</template>
<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from "vue";
import { Message, Modal } from "@arco-design/web-vue";
import { hotId, hotAdminTopics, hotSave, hotPublish, hotOffline, hotCalls, hotBudget, hotQueue, hotCancel, hotDemo, HotContent, HotEditor, HotQuestion, HotCall, HotBudget, HotSearchResult, HotSource } from "@/api/hotspotController";
const empty = (): HotContent => ({ title: "", summary: "", category: "科技", eventDate: new Date().toLocaleDateString("sv-SE", { timeZone: "Asia/Shanghai" }), sources: [], questions: [] });
const content = ref<HotContent>(empty()), editor = ref<HotEditor>(), topics = ref<HotEditor[]>([]), calls = ref<HotCall[]>([]), budget = ref<HotBudget>();
const refreshing = ref(false), saving = ref(false), queuing = ref(false), query = ref(""), fetchUrl = ref(""), questionJson = ref("");
const searchResults = ref<HotSearchResult[]>([]), confirmOpen = ref(false), approved = ref(false), reviewOpen = ref(false), reviewed = ref(false);
const operation = ref({ kind: "SEARCH", url: "", requestId: "" }), busy = computed(() => saving.value || queuing.value);
const sourceChars = computed(() => content.value.sources.reduce((n, source) => n + source.text.length, 0));
let timer: ReturnType<typeof setInterval> | undefined, alive = true;
function report(e: unknown) { Message.error(e instanceof Error ? e.message : "操作失败"); }
function statusName(s: string) { return ({ DRAFT: "草稿", PUBLISHED: "已发布", OFFLINE: "已下架" } as Record<string, string>)[s] || s; }
function kindName(s: string) { return ({ SEARCH: "搜索资料", FETCH: "读取正文", GENERATE: "生成九题" } as Record<string, string>)[s] || s; }
function select(item: HotEditor) { editor.value = JSON.parse(JSON.stringify(item)); content.value = JSON.parse(JSON.stringify(item.content)); questionJson.value = ""; reviewed.value = false; }
function newTopic() { editor.value = undefined; content.value = empty(); questionJson.value = ""; reviewed.value = false; }
async function refresh() { if (refreshing.value) return; refreshing.value = true; try { topics.value = await hotAdminTopics(); await refreshCalls(); } catch (e) { report(e); } finally { refreshing.value = false; } }
async function refreshCalls() { try { const [records, limits] = await Promise.all([hotCalls(), hotBudget()]); if (!alive) return; calls.value = records; budget.value = limits; } catch (e) { if (alive) report(e); } }
async function save(): Promise<HotEditor | undefined> {
  if (busy.value) return; saving.value = true;
  try { const value = await hotSave(content.value, editor.value?.id, editor.value?.revision); select(value); topics.value = await hotAdminTopics(); Message.success("草稿已保存"); return value; }
  catch (e) { report(e); return undefined; } finally { saving.value = false; }
}
async function publish() { const value = await save(); if (!value) return; saving.value = true; try { select(await hotPublish(value.id, value.revision)); topics.value = await hotAdminTopics(); reviewOpen.value = false; reviewed.value = false; Message.success("已发布，用户可以开始闯关"); } catch (e) { report(e); } finally { saving.value = false; } }
async function offline() { if (!editor.value || busy.value) return; saving.value = true; try { await hotOffline(editor.value.id, editor.value.revision); topics.value = await hotAdminTopics(); const updated = topics.value.find(x => x.id === editor.value?.id); if (updated) select(updated); Message.success("已下架"); } catch (e) { report(e); } finally { saving.value = false; } }
function addSource() { content.value.sources.push({ number: content.value.sources.length + 1, title: "", url: "", publishedAt: "", text: "" }); }
function removeSource(index: number) { content.value.sources.splice(index, 1); content.value.sources.forEach((s, i) => s.number = i + 1); content.value.questions = []; }
function setCorrect(q: HotQuestion, key: string) { q.options.forEach(o => o.score = Number(o.key === key)); }
function importJson() { try { const rows = JSON.parse(questionJson.value); if (!Array.isArray(rows) || rows.length !== 9 || rows.some(q => typeof q.title !== "string" || !Array.isArray(q.options) || q.options.length !== 4 || !Array.isArray(q.citations))) throw new Error("请导入完整的九道题目数组"); content.value.questions = rows; Message.success("已应用，请保存以校验证据"); } catch (e) { report(e); } }
async function loadDemo() { try { const value = await hotDemo(); newTopic(); content.value = value; Message.info("演示资料已载入，未保存、未发布，未调用模型"); } catch (e) { report(e); } }
async function prepare(kind: string, url = "") {
  if (busy.value) return;
  if (kind === "GENERATE" && !(await save())) return;
  operation.value = { kind, url, requestId: hotId() }; approved.value = false; confirmOpen.value = true;
}
async function queue() {
  if (!approved.value || queuing.value) return; queuing.value = true;
  try { await hotQueue({ ...operation.value, confirmed: true, query: query.value.trim(), topicId: editor.value?.id, revision: editor.value?.revision }); confirmOpen.value = false; Message.success("任务已获批，执行结果见调用记录"); await refreshCalls(); }
  catch (e) { report(e); } finally { queuing.value = false; }
}
async function cancel(id: string) { try { await hotCancel(id); await refreshCalls(); } catch (e) { report(e); } }
function useResult(call: HotCall) {
  if (call.kind === "SEARCH") { searchResults.value = call.result as HotSearchResult[]; Message.success("搜索结果已显示在在线资料区域"); return; }
  if (call.kind === "FETCH") {
    if (content.value.sources.length >= 5) { Message.warning("最多五份来源"); return; }
    const source = call.result as HotSource;
    if (content.value.sources.some(s => s.url === source.url)) { Message.warning("这份来源已经添加"); return; }
    content.value.sources.push({ ...source, number: content.value.sources.length + 1 }); Message.success("正文已导入草稿，请核对并保存"); return;
  }
  Modal.confirm({ title: "载入生成结果", content: "这会替换编辑区的未保存内容。生成任务可能已更新服务端草稿，载入时将读取最新修订号。", onOk: async () => { try { topics.value = await hotAdminTopics(); const current = topics.value.find(t => t.id === call.topicId); if (!current) throw new Error("专题不存在"); select(current); content.value = call.result as HotContent; } catch (e) { report(e); } } });
}
onMounted(() => { void refresh(); timer = setInterval(() => { if (calls.value.some(c => ["QUEUED", "RUNNING"].includes(c.status))) void refreshCalls(); }, 5000); });
onBeforeUnmount(() => { alive = false; if (timer) clearInterval(timer); });
</script>
<style scoped>
.admin-hot{max-width:1280px;margin:16px auto 50px}.admin-hot>header{display:flex;justify-content:space-between;align-items:center;gap:20px;margin-bottom:20px}h1{margin:0 0 10px}header p,.hint{color:#888;font-size:13px;line-height:1.8}.budget{display:flex;flex-wrap:wrap;gap:24px;background:#f5f6f8;padding:16px;margin:18px 0;border-radius:8px;font-size:13px}.admin-grid{display:grid;grid-template-columns:230px minmax(0,1fr);gap:24px}.topic-list,.editor,.call-log{border:1px solid #e7e7e7;border-radius:10px;padding:22px;background:white}.topic-list h2{font-size:16px}.topic-list button{display:block;width:100%;text-align:left;padding:14px 10px;border:0;border-bottom:1px solid #eee;background:white;cursor:pointer}.topic-list button.selected{background:#fff2e3}.topic-list b{display:block;font-weight:500;line-height:1.6}.topic-list span{display:block;color:#999;font-size:12px;margin-top:6px}.edit-heading,.section-title{display:flex;justify-content:space-between;align-items:center;gap:12px;margin-bottom:18px}.edit-heading h2{font-size:19px}.inline-fields{display:grid;grid-template-columns:1fr 1fr;gap:20px}.source-editor{border:1px solid #eee;border-radius:8px;padding:16px;margin:16px 0}.source-editor :deep(.arco-input-wrapper){margin-bottom:10px}.online,.json-editor,.question-editor{padding:16px;border:1px solid #ece9e4;border-radius:8px;margin:16px 0}.online summary,.json-editor summary,.question-editor summary{cursor:pointer;line-height:1.8;font-weight:500}.online-input{display:flex;gap:10px;margin:16px 0}.search-result{padding:14px;background:#f6f8fa;margin:12px 0}.search-result p{color:#777;line-height:1.7}.search-result small{color:#999;margin-right:14px}.question-editor label{display:block;margin:14px 0 8px}.option-editor{display:flex;gap:8px;align-items:center;margin:12px 0}.option-editor :deep(.arco-radio){white-space:nowrap}.call-log{margin-top:28px}.call-item{display:flex;justify-content:space-between;align-items:center;gap:20px;border-top:1px solid #eee;padding:16px 0}.call-item small{display:block;color:#999;margin:8px 0}.call-item p{font-size:12px;color:#777}.call-item .error{color:#b96d36}.modal-actions{display:flex;justify-content:flex-end;gap:12px;margin-top:24px}.json-editor :deep(textarea){font-family:monospace;margin:12px 0}@media(max-width:850px){.admin-grid{grid-template-columns:1fr}.admin-hot>header{flex-wrap:wrap}.topic-list{max-height:240px;overflow:auto}.edit-heading{flex-wrap:wrap}.call-item{flex-wrap:wrap}}
/* ---------- 视觉统一：热点管理 ---------- */
.admin-hot{animation:fadeUp .32s ease both}
.admin-hot>header h1{font-size:28px;letter-spacing:-.03em}
.budget{background:var(--brand-50);border:1px solid var(--brand-100);border-radius:14px;color:var(--ink-2)}
.topic-list,.editor,.call-log{border-color:var(--line);border-radius:var(--radius-lg);background:rgba(255,255,255,.94);box-shadow:var(--shadow-sm)}
.topic-list button{border-bottom:1px solid var(--line);transition:background .18s}
.topic-list button:hover{background:#fbfbfe}
.topic-list button.selected{background:var(--brand-50);border-radius:10px}
.source-editor,.online,.json-editor,.question-editor{border-color:var(--line);border-radius:var(--radius-sm)}
.search-result{background:#fbfbfe;border:1px solid var(--line);border-radius:var(--radius-sm)}
</style>

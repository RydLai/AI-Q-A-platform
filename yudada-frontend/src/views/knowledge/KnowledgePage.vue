<template>
  <main class="knowledge-page">
    <header class="pageHead">
      <div>
        <span class="eyebrow">RAG · 有出处的回答</span>
        <h2>知识库问答</h2>
        <p>上传资料，围绕内容提问，并查看回答出处。</p>
      </div>
      <a-button :loading="checking" :disabled="busy" @click="checkConnection">
        检查连接
      </a-button>
    </header>

    <a-alert
      class="statusBar"
      :type="status?.connected ? 'success' : 'info'"
      >{{ status?.message || "正在读取知识库状态…" }}</a-alert
    >

    <div class="knowledge-grid">
      <a-card class="docCard" title="我的资料">
        <label class="upload-label">
          <span class="uploadIcon">↑</span>
          <span class="uploadText">上传 PDF、Word 或 TXT</span>
          <span class="uploadHint">点击选择文件 · 单份不超过 10MB</span>
          <input
            type="file"
            accept=".pdf,.doc,.docx,.txt"
            :disabled="busy || !status?.configured"
            @change="onFileChange"
          />
        </label>
        <p class="hint">
          单份不超过 60000 字符；暂不支持图片扫描件。资料仅本人可见。
        </p>
        <p v-if="uploading" class="working">正在解析并建立索引，请稍候…</p>

        <div class="docActions">
          <a-button size="small" :loading="refreshing" :disabled="busy" @click="refresh">
            刷新资料
          </a-button>
          <span>{{ documents.length }} 份资料</span>
        </div>

        <a-empty v-if="!documents.length && !refreshing" description="上传第一份资料开始问答" />

        <article v-for="doc in documents" :key="doc.id" class="document">
          <a-checkbox
            :model-value="selected.includes(doc.id)"
            :disabled="doc.status !== 'READY' || busy"
            @change="toggle(doc.id, $event)"
          >
            <span class="filename">{{ doc.fileName }}</span>
          </a-checkbox>
          <div class="docMeta">
            <span :class="['status', doc.status.toLowerCase()]">
              {{ labels[doc.status] || doc.status }}
            </span>
            <span>{{ doc.chunkCount }} 段</span>
          </div>
          <p v-if="doc.errorMessage" class="error">{{ doc.errorMessage }}</p>
          <a-popconfirm content="删除资料及其检索索引？" @ok="remove(doc.id)">
            <a-button size="mini" status="danger" :disabled="busy">删除</a-button>
          </a-popconfirm>
        </article>
      </a-card>

      <a-card class="chatCard" title="资料问答与出题">
        <p class="hint">
          {{ selected.length ? `已选择 ${selected.length} 份资料` : "未勾选时检索全部可用资料" }}
        </p>
        <a-textarea
          v-model="question"
          placeholder="输入问题或出题主题，例如：根据资料中的上传规范生成单选题"
          :max-length="2000"
          show-word-limit
          :auto-size="{ minRows: 4, maxRows: 8 }"
          :disabled="busy"
        />
        <a-button
          class="ask"
          type="primary"
          size="large"
          :loading="asking"
          :disabled="busy || !canAsk"
          @click="ask"
        >
          提问
        </a-button>

        <div class="question-controls">
          <label>
            题目数量
            <a-input-number
              v-model="questionCount"
              :min="1"
              :max="10"
              :precision="0"
              :disabled="busy"
              size="small"
              style="width: 85px"
            />
          </label>
          <a-button
            :loading="generating"
            :disabled="busy || !canAsk"
            @click="generateQuestions"
          >
            生成题目 JSON
          </a-button>
        </div>
        <p v-if="generating" class="hint">
          正在检索资料并生成题目，完成后会校验格式、答案和出处…
        </p>

        <section v-if="generated" class="answer" aria-live="polite">
          <h3>{{ generated.grounded ? "题目 JSON" : "资料不足" }}</h3>
          <p>{{ generated.message }}</p>
          <a-button v-if="generated.grounded" size="small" @click="copyQuestions">
            复制 JSON
          </a-button>
          <pre class="question-json">{{ questionsJson }}</pre>
        </section>

        <p v-if="asking" class="hint">正在检索资料并整理回答…</p>
        <section v-if="answer" class="answer" aria-live="polite">
          <h3>{{ answer.grounded ? "资料回答" : "暂未找到依据" }}</h3>
          <p class="preserve">{{ answer.answer }}</p>
          <h4 v-if="answer.sources.length">引用资料</h4>
          <details
            v-for="source in answer.sources"
            :key="source.number"
            class="source"
            open
          >
            <summary>[{{ source.number }}] {{ source.fileName }} · 第 {{ source.chunkIndex }} 段</summary>
            <p class="preserve">{{ source.text }}</p>
          </details>
        </section>
      </a-card>
    </div>
  </main>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { Message } from "@arco-design/web-vue";
import { listDocuments, getKnowledgeStatus, checkKnowledge, uploadDocument, deleteDocument, askKnowledge, generateKnowledgeQuestions,
  KnowledgeDocument, KnowledgeStatus, KnowledgeAnswer, KnowledgeQuestions } from "@/api/knowledgeController";
const documents = ref<KnowledgeDocument[]>([]);
const status = ref<KnowledgeStatus>();
const selected = ref<string[]>([]);
const question = ref("");
const answer = ref<KnowledgeAnswer>();
const generated = ref<KnowledgeQuestions>();
const questionCount = ref(3), generating = ref(false);
const questionsJson = computed(() => generated.value ? JSON.stringify(generated.value, null, 2) : "");
const uploading = ref(false), asking = ref(false), checking = ref(false), deleting = ref(false), refreshing = ref(false);
const busy = computed(() => uploading.value || asking.value || checking.value || deleting.value || generating.value);
const canAsk = computed(() => !!question.value.trim() && !!status.value?.configured && documents.value.some(d => d.status === "READY"));
const labels: Record<string, string> = { READY: "可用", PROCESSING: "处理中", FAILED: "处理失败", DELETING: "待完成删除，可重试" };
function data<T>(response: { data: { code: number; data: T; message?: string } }): T {
  if (response.data.code !== 0) throw new Error(response.data.message || "请求失败");
  return response.data.data;
}
function report(error: unknown) { Message.error(error instanceof Error ? error.message : "请求失败，请重试"); }
async function refresh() {
  if (refreshing.value) return;
  refreshing.value = true;
  try {
    documents.value = data(await listDocuments());
    selected.value = selected.value.filter(id => documents.value.some(d => d.id === id && d.status === "READY"));
  } catch (e) { report(e); } finally { refreshing.value = false; }
}
function toggle(id: string, checked: boolean) { selected.value = checked ? [...new Set([...selected.value, id])] : selected.value.filter(v => v !== id); }
async function checkConnection() {
  if (busy.value) return;
  checking.value = true;
  try { status.value = data(await checkKnowledge()); }
  catch (e) { if (status.value) status.value.connected = false; report(e); }
  finally { checking.value = false; }
}
async function upload(file: File) {
  if (busy.value) return;
  if (!/\.(pdf|docx?|txt)$/i.test(file.name) || !file.size || file.size > 10 * 1024 * 1024) {
    Message.warning("请选择 10MB 以内的 PDF、Word 或 TXT 文件"); return;
  }
  uploading.value = true;
  try { data(await uploadDocument(file)); Message.success("资料已可用于问答"); }
  catch (e) { report(e); }
  finally { uploading.value = false; await refresh(); }
}
async function onFileChange(event: Event) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0]; input.value = "";
  if (file) await upload(file);
}
async function remove(id: string) {
  if (busy.value) return;
  deleting.value = true;
  try { data(await deleteDocument(id)); answer.value = undefined; generated.value = undefined; Message.success("资料已删除"); }
  catch (e) { report(e); }
  finally { deleting.value = false; await refresh(); }
}
async function ask() {
  if (busy.value || !canAsk.value) return;
  asking.value = true; answer.value = undefined;
  try { answer.value = data(await askKnowledge(question.value.trim(), [...selected.value])); }
  catch (e) { report(e); }
  finally { asking.value = false; }
}
async function generateQuestions() {
  if (busy.value || !canAsk.value || !Number.isInteger(questionCount.value) || questionCount.value < 1 || questionCount.value > 10) return;
  generating.value = true; generated.value = undefined;
  try { generated.value = data(await generateKnowledgeQuestions(question.value.trim(), [...selected.value], questionCount.value)); }
  catch (e) { report(e); }
  finally { generating.value = false; }
}
async function copyQuestions() {
  try { await navigator.clipboard.writeText(questionsJson.value); Message.success("题目 JSON 已复制"); }
  catch (e) { Message.error("复制失败，请手动选择 JSON 文本复制"); }
}
onMounted(async () => {
  await refresh();
  try { status.value = data(await getKnowledgeStatus()); } catch (e) { report(e); }
});
</script>

<style scoped>
.knowledge-page {
  max-width: 1160px;
  margin: auto;
  animation: fadeUp 0.35s ease both;
}

.pageHead {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 18px;
}

.pageHead h2 {
  margin: 6px 0 0;
  font-size: 30px;
  letter-spacing: -0.03em;
}

.pageHead p {
  margin: 6px 0 0;
  color: var(--ink-3);
  font-size: 13.5px;
}

.statusBar {
  margin-bottom: 18px;
}

.knowledge-grid {
  display: grid;
  grid-template-columns: minmax(280px, 1fr) minmax(0, 1.9fr);
  gap: 20px;
  align-items: start;
}

.docCard,
.chatCard {
  background: rgba(255, 255, 255, 0.92);
}

.upload-label {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  padding: 24px 16px;
  border: 1.5px dashed var(--brand-200);
  border-radius: var(--radius-md);
  background: var(--brand-50);
  cursor: pointer;
  text-align: center;
  transition: border-color 0.2s ease, background 0.2s ease;
}

.upload-label:hover {
  border-color: var(--brand-400);
  background: var(--brand-100);
}

.uploadIcon {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  margin-bottom: 4px;
  border-radius: 11px;
  background: #fff;
  color: var(--brand-600);
  font-size: 18px;
  font-weight: 700;
  box-shadow: var(--shadow-xs);
}

.uploadText {
  color: var(--brand-700);
  font-size: 13.5px;
  font-weight: 600;
}

.uploadHint {
  color: var(--ink-4);
  font-size: 11.5px;
}

.upload-label input {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  opacity: 0;
  cursor: pointer;
}

.hint {
  color: var(--ink-3);
  font-size: 12.5px;
  line-height: 1.7;
}

.working {
  color: var(--brand-600);
  font-size: 12.5px;
}

.docActions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin: 14px 0 4px;
  padding-top: 14px;
  border-top: 1px solid var(--line);
}

.docActions span {
  color: var(--ink-4);
  font-size: 11.5px;
}

.document {
  padding: 14px 0;
  border-bottom: 1px solid var(--line);
  overflow-wrap: anywhere;
}

.document:last-child {
  border-bottom: none;
}

.filename {
  color: var(--ink-1);
  font-size: 13px;
  font-weight: 500;
}

.docMeta {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 8px 0;
  color: var(--ink-4);
  font-size: 11.5px;
}

.status {
  padding: 1px 8px;
  border-radius: 999px;
  background: var(--teal-soft);
  color: var(--teal);
  font-size: 11px;
  font-weight: 500;
}

.status.processing {
  background: #fff6e6;
  color: #b37c17;
}

.status.failed {
  background: #ffeef0;
  color: var(--danger);
}

.document .error {
  color: var(--danger);
  font-size: 12px;
}

.chatCard :deep(.arco-textarea-wrapper) {
  border-radius: var(--radius-md);
  background: #fbfbfe;
}

.ask {
  width: 120px;
  margin-top: 14px;
}

.answer {
  margin-top: 26px;
  padding-top: 20px;
  border-top: 1px solid var(--line);
}

.answer h3 {
  margin: 0 0 8px;
  font-size: 17px;
}

.answer h4 {
  margin: 20px 0 8px;
  font-size: 13.5px;
}

.preserve {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  line-height: 1.9;
  color: var(--ink-2);
}

.source {
  margin: 10px 0;
  padding: 12px 14px;
  border: 1px solid var(--line);
  border-radius: var(--radius-sm);
  background: #fbfbfe;
}

.source summary {
  cursor: pointer;
  overflow-wrap: anywhere;
  color: var(--ink-2);
  font-size: 12.5px;
}

.source p {
  margin: 8px 0 0;
  font-size: 12.5px;
  color: var(--ink-3);
}

.question-controls {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
  margin-top: 18px;
}

.question-controls label {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--ink-2);
  font-size: 12.5px;
}

.question-json {
  margin-top: 12px;
  padding: 16px;
  max-height: 600px;
  overflow: auto;
  border: 1px solid var(--line);
  border-radius: var(--radius-sm);
  background: #fafaff;
  font-size: 12px;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

@media (max-width: 820px) {
  .knowledge-grid {
    grid-template-columns: 1fr;
  }

  .pageHead {
    flex-wrap: wrap;
  }

  .pageHead h2 {
    font-size: 24px;
  }
}
</style>

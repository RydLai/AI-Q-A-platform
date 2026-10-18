<template>
  <main class="play-page">
    <router-link to="/hotspots" class="back">← 热点知识闯关</router-link>
    <a-alert v-if="error" type="error">{{ error }} <a-button size="mini" @click="load">重新加载进度</a-button></a-alert>
    <a-spin :loading="loading" style="display:block;min-height:200px">
      <template v-if="attempt">
        <header><span class="eyebrow">专题挑战 · 内容版本 {{ attempt.version }}</span><h1>{{ attempt.title }}</h1><p>每关 3 题，答对至少 2 题通关。进度自动保存。</p></header>
        <ol class="stage-map"><li v-for="(label, i) in stages" :key="label" :class="{ active: attempt.stage === i + 1, passed: attempt.stage > i + 1 }"><b>{{ attempt.stage > i + 1 ? '✓' : i + 1 }}</b><span>{{ label }}</span></li></ol>
        <section v-if="attempt.status === 'COMPLETED'" class="victory">
          <div class="stars">{{ '★'.repeat(attempt.stars) }}{{ '☆'.repeat(3 - attempt.stars) }}</div><h2>三关完成，知识已入袋！</h2>
          <p>本轮答对 {{ attempt.correctCount }} / 9 题，获得 {{ attempt.stars }} 星。通关记录已保存，重复练习不会重复发放奖励。</p>
          <a-popconfirm content="重新练习会重置本轮进度，已有通关记录保留。继续？" @ok="replay"><a-button :loading="submitting">再练一次</a-button></a-popconfirm>
          <router-link to="/hotspots">看看其他专题 →</router-link>
        </section>
        <section v-if="showReview && lastResult" class="review-panel">
          <h2>第 {{ lastResult.stage }} 关 · {{ lastResult.passed ? '通过' : '再试一次' }}</h2><p>本关答对 {{ lastResult.correctCount }} / 3 题</p>
          <article v-for="(review, index) in lastResult.reviews" :key="index" class="review-card">
            <a-tag :color="review.correct ? 'green' : 'red'">{{ review.correct ? '答对了' : '需要复习' }}</a-tag><h3>{{ review.title }}</h3>
            <p>你的选择 {{ review.selected }} · 正确选项 {{ review.correctAnswer }}</p><p>{{ review.explanation }}</p>
            <blockquote>{{ review.evidence }}</blockquote><a v-for="source in review.sources" :key="source.number" :href="source.url" target="_blank" rel="noopener noreferrer">[{{ source.number }}] {{ source.title }}{{ source.publishedAt ? ` · ${source.publishedAt}` : '' }} ↗</a>
          </article>
          <a-button v-if="attempt.status !== 'COMPLETED'" type="primary" @click="continuePlaying">{{ lastResult.passed ? '进入下一关' : '重新挑战本关' }}</a-button>
        </section>
        <section v-if="attempt.status !== 'COMPLETED' && !showReview" class="questions">
          <h2>第 {{ attempt.stage }} 关 · {{ stages[attempt.stage - 1] }}</h2>
          <article v-for="(question, index) in attempt.questions" :key="`${attempt.stage}-${index}`" class="question-card">
            <h3><span>{{ index + 1 }}</span>{{ question.title }}</h3>
            <a-radio-group v-model="choices[index]" direction="vertical" :disabled="submitting" @change="saveProgress">
              <a-radio v-for="option in question.options" :key="option.key" :value="option.key">{{ option.key }}. {{ option.value }}</a-radio>
            </a-radio-group>
          </article>
          <footer><span>{{ saving ? '保存选择中…' : saveError ? '选择尚未同步，可提交本关一起保存' : '选择已自动保存' }}</span><a-button type="primary" size="large" :loading="submitting" :disabled="choices.some(v => !v)" @click="submit">提交本关</a-button></footer>
        </section>
      </template>
    </a-spin>
  </main>
</template>
<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from "vue";
import { useRoute } from "vue-router";
import { hotId, hotStart, hotSaveChoices, hotSubmit, HotAttempt } from "@/api/hotspotController";
const route = useRoute();
const attempt = ref<HotAttempt>(), choices = ref(["", "", ""]), loading = ref(false), submitting = ref(false), error = ref("");
const saving = ref(false), saveError = ref(false), showReview = ref(false);
const stages = ["发生了什么", "读懂知识点", "识别误区"];
const lastResult = computed(() => attempt.value?.results[attempt.value.results.length - 1]);
let pendingSave = Promise.resolve(), submissionId = "", alive = true, generation = 0;
function apply(value: HotAttempt, review = true) { attempt.value = value; choices.value = value.draftChoices.length === 3 ? [...value.draftChoices] : ["", "", ""]; showReview.value = review && !!value.results.length && !value.draftChoices.some(Boolean); }
async function load() {
  const run = ++generation; loading.value = true; error.value = "";
  try { const result = await hotStart(String(route.params.id)); if (alive && run === generation) { apply(result); submissionId = ""; saveError.value = false; } }
  catch (e) { if (run === generation) { attempt.value = undefined; error.value = e instanceof Error ? e.message : "挑战加载失败"; } }
  finally { if (run === generation) loading.value = false; }
}
function saveProgress() {
  if (!attempt.value || submitting.value) return;
  submissionId = ""; const id = attempt.value.id, stage = attempt.value.stage, selected = [...choices.value];
  saving.value = true;
  pendingSave = pendingSave.then(async () => { try { await hotSaveChoices(id, stage, selected); saveError.value = false; } catch { saveError.value = true; } }).finally(() => { saving.value = false; });
}
async function submit() {
  if (!attempt.value || submitting.value || choices.value.some(v => !v)) return;
  submitting.value = true; error.value = "";
  const run = generation;
  const id = attempt.value.id, stage = attempt.value.stage, selected = [...choices.value];
  if (!submissionId) submissionId = hotId();
  try { await pendingSave; const result = await hotSubmit(id, stage, selected, submissionId); if (alive && run === generation) { apply(result); submissionId = ""; } }
  catch (e) { if (run === generation) error.value = e instanceof Error ? e.message : "提交失败，可重试本次提交"; }
  finally { submitting.value = false; }
}
function continuePlaying() { showReview.value = false; choices.value = ["", "", ""]; submissionId = ""; }
async function replay() {
  if (submitting.value) return; submitting.value = true;
  try { apply(await hotStart(String(route.params.id), true), false); submissionId = ""; }
  catch (e) { error.value = e instanceof Error ? e.message : "重新练习失败"; }
  finally { submitting.value = false; }
}
watch(() => route.params.id, load);
onMounted(load);onBeforeUnmount(() => { alive = false; generation++; });
</script>
<style scoped>
.play-page{max-width:820px;margin:20px auto 60px}.back{color:#9b653d;text-decoration:none}.eyebrow{color:#a86b37;font-size:12px;letter-spacing:1px}header{margin-top:28px}h1{font-size:30px;line-height:1.5}header p{color:#888}.stage-map{padding:0;display:flex;gap:12px;list-style:none;margin:28px 0}.stage-map li{flex:1;display:flex;align-items:center;gap:10px;padding:14px;background:#f4f3f0;border-radius:10px;color:#999}.stage-map b{display:grid;place-items:center;background:#e7e4de;width:28px;height:28px;border-radius:50%}.stage-map .active{background:#fff0dd;color:#a45f21}.stage-map .active b{background:#d78a43;color:white}.stage-map .passed{background:#eaf6f0;color:#35866b}.question-card,.review-card{padding:24px;background:white;border:1px solid #e8e5df;border-radius:12px;margin:16px 0}.question-card h3{display:flex;gap:12px;font-size:17px;line-height:1.7}.question-card h3 span{color:#be7d40}.question-card :deep(.arco-radio-group){display:flex;gap:12px;width:100%}.question-card :deep(.arco-radio){padding:12px;border:1px solid #eee;border-radius:8px;width:100%;box-sizing:border-box;white-space:normal;line-height:1.7}.questions footer{display:flex;justify-content:space-between;align-items:center;gap:16px;margin-top:24px}.questions footer span{font-size:12px;color:#888}.review-card p{line-height:1.8;white-space:pre-wrap}.review-card blockquote{margin:16px 0;padding:14px;border-left:3px solid #d5ac75;background:#faf7f1;white-space:pre-wrap;line-height:1.8}.review-card a{display:block;color:#4b8075;font-size:13px;margin-top:10px;overflow-wrap:anywhere}.victory{padding:30px;text-align:center;background:#fff6e7;border-radius:14px;margin:24px 0}.stars{font-size:44px;letter-spacing:8px;color:#dc9c36}.victory p{line-height:1.8;color:#846b4f}.victory a{display:inline-block;margin-left:20px;color:#98652d}@media(max-width:550px){.stage-map{gap:6px}.stage-map li{flex-direction:column;padding:12px 4px;font-size:12px}.question-card,.review-card{padding:16px}h1{font-size:24px}}

/* ---------- 视觉统一：热点闯关 ---------- */
.play-page{animation:fadeUp .35s ease both}
.back{display:inline-flex;margin-bottom:6px;color:var(--ink-3);font-size:13px;transition:color .18s}
.back:hover{color:#b96b34}
.play-page header{margin-top:22px}
.play-page .eyebrow{color:#b96b34;font-weight:700;letter-spacing:.14em}
.play-page h1{margin:10px 0 8px;font-size:clamp(26px,3.4vw,34px);letter-spacing:-.03em;line-height:1.3}
.play-page header p{color:var(--ink-3);font-size:13.5px;line-height:1.8}
.stage-map{gap:12px;margin:26px 0}
.stage-map li{padding:14px 16px;border:1px solid var(--line);border-radius:14px;background:rgba(255,255,255,.7);color:var(--ink-3);font-size:13px;transition:all .2s}
.stage-map b{width:26px;height:26px;background:#f0eef7;color:var(--ink-3);font-size:12px}
.stage-map .active{border-color:#f0c9a3;background:#fff6ea;color:#a45f21;box-shadow:0 8px 20px -16px rgba(196,113,58,.8)}
.stage-map .active b{background:linear-gradient(135deg,#e79a52,#d07a33);box-shadow:0 6px 12px -8px rgba(196,113,58,.9)}
.stage-map .passed{border-color:#cdeade;background:#effaf5;color:#2f8669}
.stage-map .passed b{background:#d8f1e7;color:#2f8669}
.question-card,.review-card{border:1px solid var(--line);border-radius:20px;background:rgba(255,255,255,.94);box-shadow:var(--shadow-sm);transition:border-color .2s,box-shadow .2s}
.question-card:hover{border-color:var(--brand-200);box-shadow:var(--shadow-md)}
.question-card h3{font-size:17px;letter-spacing:-.01em}
.question-card h3 span{color:#c07a3d}
.question-card :deep(.arco-radio-group){display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:10px;width:100%}
.question-card :deep(.arco-radio){border:1px solid var(--line);border-radius:11px;background:#fbfbfe;transition:all .18s;padding:12px 14px;width:100%;box-sizing:border-box;white-space:normal;line-height:1.7}
.question-card :deep(.arco-radio:hover){border-color:#ecc8a4;background:#fff}
.question-card :deep(.arco-radio-checked){border-color:#e0a870;background:#fff7ee;box-shadow:0 8px 18px -14px rgba(196,113,58,.9)}
.questions footer{margin-top:26px;padding:16px 20px;border:1px solid var(--line);border-radius:16px;background:rgba(255,255,255,.8)}
.victory{padding:34px;border:1px solid #f3dfbe;border-radius:22px;background:
  radial-gradient(80% 120% at 50% 0%, #fff9ec, transparent 60%),
  linear-gradient(140deg,#fff6e7,#fffdf8);box-shadow:var(--shadow-md)}
.stars{color:#e0a03c;text-shadow:0 8px 18px rgba(224,160,60,.25)}
.victory h2{letter-spacing:-.02em}
.victory a{font-weight:600}
.review-card{background:rgba(255,255,255,.94)}
.review-card h3{font-size:16px;line-height:1.6}
.review-card blockquote{margin:16px 0;padding:14px 16px;border-left:3px solid #dfae76;border-radius:0 10px 10px 0;background:#faf6ef}
@media(max-width:600px){.question-card :deep(.arco-radio-group){grid-template-columns:1fr}}
</style>

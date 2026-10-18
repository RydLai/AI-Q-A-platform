<template>
  <div id="doAnswerPage" class="answerPage">
    <div v-if="!questionContent.length" class="emptyWrap">
      <div class="emptyArt">?</div>
      <a-empty description="暂无可用题目">
        <a-button @click="router.push(`/app/detail/${appId}`)">返回应用</a-button>
      </a-empty>
    </div>

    <template v-else>
      <header class="answerHeader">
        <div class="appMeta">
          <span class="eyebrow">答题挑战</span>
          <h1>{{ app.appName }}</h1>
          <p>{{ app.appDesc }}</p>
        </div>

        <div class="progressCard">
          <div class="progressTop">
            <span>答题进度</span>
            <b>{{ current }} / {{ questionContent.length }}</b>
          </div>
          <div class="progressTrack">
            <span :style="{ width: `${progressPercent}%` }" />
          </div>
          <small>已作答 {{ answeredCount }} 题 · 可随时回看修改</small>
        </div>
      </header>

      <section class="questionCard">
        <div class="qHead">
          <span class="qBadge">第 {{ current }} 题</span>
          <span class="qTotal">共 {{ questionContent.length }} 题</span>
        </div>

        <h2>{{ currentQuestion?.title }}</h2>

        <a-radio-group
          class="optionList"
          :disabled="submitting"
          direction="vertical"
          v-model="currentAnswer"
          @change="doRadioChange"
        >
          <a-radio
            v-for="option in currentQuestion?.options"
            :key="option.key"
            :value="option.key"
            class="option"
          >
            <span class="optKey">{{ option.key }}</span>
            <span class="optText">{{ option.value }}</span>
          </a-radio>
        </a-radio-group>

        <footer class="qFooter">
          <a-button
            :disabled="submitting || current <= 1"
            @click="current -= 1"
          >
            ← 上一题
          </a-button>

          <div class="dots" aria-hidden="true">
            <span
              v-for="(item, index) in questionContent"
              :key="index"
              :class="{
                done: answerList[index],
                current: current === index + 1,
              }"
            />
          </div>

          <a-button
            v-if="current < questionContent.length"
            type="primary"
            :disabled="submitting || !currentAnswer"
            @click="current += 1"
          >
            下一题 →
          </a-button>
          <a-button
            v-else
            type="primary"
            :loading="submitting"
            :disabled="!currentAnswer"
            @click="doSubmit"
          >
            {{ submitting ? "评分中…" : "查看结果" }}
          </a-button>
        </footer>
      </section>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, defineProps, reactive, ref, watch } from "vue";
import API from "@/api";
import { useRouter } from "vue-router";
import { listQuestionVoByPageUsingPost } from "@/api/questionController";
import { getAppVoByIdUsingGet } from "@/api/appController";
import {
  addUserAnswerUsingPost,
  generateUserAnswerIdUsingGet,
} from "@/api/userAnswerController";
import message from "@arco-design/web-vue/es/message";
const props = defineProps<{ appId: string }>();
const router = useRouter();
const app = ref<API.AppVO>({});
const questionContent = ref<API.QuestionContentDTO[]>([]);
const current = ref(1),
  submitting = ref(false);
const answerList = reactive<string[]>([]);
const id = ref<string>();
const currentQuestion = computed(
  () => questionContent.value[current.value - 1]
);
const currentAnswer = computed({
  get: () => answerList[current.value - 1],
  set: (value: string) => {
    answerList[current.value - 1] = value;
  },
});
const questionOptions = computed(
  () =>
    currentQuestion.value?.options?.map((option) => ({
      label: option.key + "、" + option.value,
      value: option.key,
    })) || []
);
const answeredCount = computed(
  () => answerList.filter((item) => !!item).length
);
const progressPercent = computed(() => {
  if (!questionContent.value.length) return 0;
  return Math.round((current.value / questionContent.value.length) * 100);
});
const doRadioChange = (value: string) => {
  answerList[current.value - 1] = value;
};
watch(
  () => props.appId,
  async (appId) => {
    questionContent.value = [];
    answerList.splice(0);
    current.value = 1;
    id.value = undefined;
    if (!appId) return;
    try {
      const [a, q] = await Promise.all([
        getAppVoByIdUsingGet({ id: appId as any }),
        listQuestionVoByPageUsingPost({
          appId: appId as any,
          current: 1,
          pageSize: 1,
          sortField: "createTime",
          sortOrder: "descend",
        }),
      ]);
      if (props.appId !== appId) return;
      if (a.data.code !== 0 || q.data.code !== 0)
        throw new Error(a.data.message || q.data.message);
      app.value = a.data.data || {};
      questionContent.value = q.data.data?.records?.[0]?.questionContent || [];
    } catch (error: any) {
      message.error(error.message || "加载题目失败");
    }
  },
  { immediate: true }
);
const doSubmit = async () => {
  if (submitting.value) return;
  if (
    !questionContent.value.length ||
    questionContent.value.some(
      (q, i) => !q.options?.some((o) => o.key === answerList[i])
    )
  ) {
    message.warning("请完成所有题目");
    return;
  }
  submitting.value = true;
  const appId = props.appId;
  const choices = [...answerList];
  try {
    if (!id.value) {
      const generated = await generateUserAnswerIdUsingGet();
      if (generated.data.code !== 0 || !generated.data.data)
        throw new Error(generated.data.message || "生成答题编号失败");
      if (props.appId !== appId) return;
      id.value = String(generated.data.data);
    }
    const res = await addUserAnswerUsingPost({
      appId: appId as any,
      choices,
      id: id.value as any,
    });
    if (res.data.code !== 0 || !res.data.data)
      throw new Error(res.data.message || "提交失败");
    if (props.appId === appId)
      await router.push("/answer/result/" + res.data.data);
  } catch (error: any) {
    message.error(error.message || "提交失败，请重试");
  } finally {
    submitting.value = false;
  }
};
</script>

<style scoped>
.answerPage {
  max-width: 880px;
  margin: 0 auto;
}

.emptyWrap {
  padding: 60px 20px;
  text-align: center;
}

.emptyArt {
  display: grid;
  place-items: center;
  width: 64px;
  height: 64px;
  margin: 0 auto 12px;
  border-radius: 20px;
  background: var(--brand-50);
  color: var(--brand-400);
  font-size: 28px;
  font-weight: 700;
}

.answerHeader {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 280px;
  gap: 26px;
  align-items: end;
  margin-bottom: 26px;
}

.appMeta h1 {
  margin: 8px 0 8px;
  font-size: clamp(26px, 3.2vw, 36px);
  line-height: 1.24;
  letter-spacing: -0.03em;
}

.appMeta p {
  margin: 0;
  color: var(--ink-3);
  font-size: 14px;
  line-height: 1.75;
}

.progressCard {
  padding: 18px 20px;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  background: rgba(255, 255, 255, 0.78);
  box-shadow: var(--shadow-sm);
}

.progressTop {
  display: flex;
  align-items: center;
  justify-content: space-between;
  color: var(--ink-3);
  font-size: 12px;
}

.progressTop b {
  color: var(--brand-700);
  font-size: 14px;
}

.progressTrack {
  height: 8px;
  margin: 10px 0 9px;
  overflow: hidden;
  border-radius: 999px;
  background: var(--brand-50);
}

.progressTrack span {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: linear-gradient(90deg, var(--brand-400), var(--brand-600), var(--teal));
  transition: width 0.35s cubic-bezier(0.2, 0.8, 0.2, 1);
}

.progressCard small {
  color: var(--ink-4);
  font-size: 11.5px;
}

.questionCard {
  padding: 36px;
  border: 1px solid var(--line);
  border-radius: var(--radius-xl);
  background: rgba(255, 255, 255, 0.92);
  box-shadow: var(--shadow-lg);
  animation: fadeUp 0.35s ease both;
}

.qHead {
  display: flex;
  align-items: center;
  gap: 12px;
}

.qBadge {
  padding: 5px 13px;
  border-radius: 999px;
  background: var(--brand-50);
  color: var(--brand-700);
  font-size: 12px;
  font-weight: 600;
}

.qTotal {
  color: var(--ink-4);
  font-size: 12px;
}

.questionCard h2 {
  margin: 18px 0 24px;
  font-size: clamp(20px, 2.4vw, 26px);
  line-height: 1.55;
  letter-spacing: -0.02em;
}

.optionList {
  display: flex;
  flex-direction: column;
  gap: 12px;
  width: 100%;
}

.optionList :deep(.arco-radio) {
  display: flex;
  align-items: center;
  width: 100%;
  margin: 0;
  padding: 15px 18px;
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  background: #fbfbfe;
  transition: border-color 0.18s ease, background 0.18s ease,
    box-shadow 0.18s ease, transform 0.18s ease;
}

.optionList :deep(.arco-radio:hover) {
  border-color: var(--brand-200);
  background: #fff;
  transform: translateX(2px);
}

.optionList :deep(.arco-radio-checked) {
  border-color: var(--brand-400);
  background: var(--brand-50);
  box-shadow: 0 8px 20px -14px rgba(90, 72, 240, 0.8);
}

.optionList :deep(.arco-radio-icon) {
  margin-right: 12px;
}

.optionList :deep(.arco-radio-label) {
  flex: 1;
  min-width: 0;
}

.optKey {
  display: inline-grid;
  place-items: center;
  width: 26px;
  height: 26px;
  margin-right: 12px;
  border-radius: 8px;
  background: #f0eff8;
  color: var(--ink-2);
  font-size: 12px;
  font-weight: 700;
  vertical-align: middle;
}

.optionList :deep(.arco-radio-checked) .optKey {
  background: var(--brand-500);
  color: #fff;
}

.optText {
  font-size: 14.5px;
  line-height: 1.65;
  color: var(--ink-1);
  vertical-align: middle;
}

.qFooter {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-top: 32px;
  padding-top: 22px;
  border-top: 1px solid var(--line);
}

.dots {
  display: flex;
  align-items: center;
  gap: 7px;
}

.dots span {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--line-strong);
  transition: all 0.2s ease;
}

.dots span.done {
  background: var(--brand-300);
}

.dots span.current {
  width: 22px;
  border-radius: 999px;
  background: var(--brand-600);
}

@media (max-width: 760px) {
  .answerHeader {
    grid-template-columns: 1fr;
    gap: 16px;
  }

  .questionCard {
    padding: 22px;
    border-radius: var(--radius-lg);
  }

  .qFooter {
    flex-wrap: wrap;
  }

  .dots {
    order: 3;
    width: 100%;
    justify-content: center;
  }
}
</style>

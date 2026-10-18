<template>
  <div id="addQuestionPage" class="questionPage">
    <PageHeader
      eyebrow="应用配置"
      title="设置题目"
      description="为每道题添加题干与选项，选择题目的分值与结果；也可以让 AI 根据应用信息一键出题。"
    >
      <a-button @click="addQuestion(questionContent.length)">添加题目</a-button>
      <AiGenerateQuestionDrawer
        :appId="appId"
        :onSuccess="onAiGenerateSuccess"
        :onSSESuccess="onAiGenerateSuccessSSE"
        :onSSEClose="onSSEClose"
        :onSSEStart="onSSEStart"
      />
      <a-button @click="router.push(`/app/detail/${appId}`)">返回应用</a-button>
    </PageHeader>

    <a-form
      :model="questionContent"
      layout="vertical"
      class="questionForm"
      @submit="handleSubmit"
    >
      <div class="appTagBar">
        <span class="appTag">应用编号</span>
        <b>#{{ appId || "—" }}</b>
        <span class="appTagHint">共 {{ questionContent.length }} 道题目</span>
      </div>

      <div v-if="!questionContent.length" class="emptyQuestions">
        <div class="emptyArt">✎</div>
        <h3>还没有题目</h3>
        <p>先添加第一道题，或让 AI 根据应用描述生成一组题目。</p>
        <a-button type="primary" @click="addQuestion(0)">添加第一题</a-button>
      </div>

      <section
        v-for="(question, index) in questionContent"
        :key="index"
        class="questionBlock"
      >
        <header class="qBlockHead">
          <span class="qNo">Q{{ String(index + 1).padStart(2, "0") }}</span>
          <h3>题目 {{ index + 1 }}</h3>
          <a-space size="small">
            <a-button size="small" @click="addQuestion(index + 1)">
              在下方插入
            </a-button>
            <a-button size="small" status="danger" @click="deleteQuestion(index)">
              删除题目
            </a-button>
          </a-space>
        </header>

        <a-form-item label="题干">
          <a-textarea
            v-model="question.title"
            placeholder="请输入题目内容"
            :auto-size="{ minRows: 2, maxRows: 5 }"
          />
        </a-form-item>

        <div class="optionsHead">
          <h4>选项（{{ question.options?.length ?? 0 }}）</h4>
          <a-button
            size="small"
            @click="addQuestionOption(question, question.options?.length ?? 0)"
          >
            添加选项
          </a-button>
        </div>

        <div
          v-for="(option, optionIndex) in question.options"
          :key="optionIndex"
          class="optionBlock"
        >
          <div class="optionTop">
            <span class="optKey">{{ option.key || "?" }}</span>
            <span class="optIndex">选项 {{ optionIndex + 1 }}</span>
            <a-space size="mini" class="optionActions">
              <a-button
                size="mini"
                @click="addQuestionOption(question, optionIndex + 1)"
              >
                插入
              </a-button>
              <a-button
                size="mini"
                status="danger"
                @click="deleteQuestionOption(question, optionIndex as any)"
              >
                删除
              </a-button>
            </a-space>
          </div>

          <div class="optionGrid">
            <a-form-item label="选项 key">
              <a-input v-model="option.key" placeholder="A / B / C" />
            </a-form-item>
            <a-form-item label="选项值">
              <a-input v-model="option.value" placeholder="选项内容" />
            </a-form-item>
            <a-form-item label="选项结果">
              <a-input v-model="option.result" placeholder="测评类结果标签" />
            </a-form-item>
            <a-form-item label="选项得分">
              <a-input-number
                v-model="option.score"
                placeholder="得分类分值"
                style="width: 100%"
              />
            </a-form-item>
          </div>
        </div>
      </section>

      <div v-if="questionContent.length" class="submitBar">
        <a-button type="primary" html-type="submit" size="large">
          保存题目
        </a-button>
        <span>保存后将跳转到应用详情页。</span>
      </div>
    </a-form>
  </div>
</template>

<script setup lang="ts">
import { defineProps, ref, watchEffect, withDefaults } from "vue";
import API from "@/api";
import { useRouter } from "vue-router";
import {
  addQuestionUsingPost,
  editQuestionUsingPost,
  listQuestionVoByPageUsingPost,
} from "@/api/questionController";
import message from "@arco-design/web-vue/es/message";
import AiGenerateQuestionDrawer from "@/views/add/components/AiGenerateQuestionDrawer.vue";
import PageHeader from "@/components/PageHeader.vue";

interface Props {
  appId: string;
}

const props = withDefaults(defineProps<Props>(), {
  appId: () => {
    return "";
  },
});

const router = useRouter();

// 题目内容结构（理解为题目列表）
const questionContent = ref<API.QuestionContentDTO[]>([]);

/**
 * 添加题目
 * @param index
 */
const addQuestion = (index: number) => {
  questionContent.value.splice(index, 0, {
    title: "",
    options: [],
  });
};

/**
 * 删除题目
 * @param index
 */
const deleteQuestion = (index: number) => {
  questionContent.value.splice(index, 1);
};

/**
 * 添加题目选项
 * @param question
 * @param index
 */
const addQuestionOption = (question: API.QuestionContentDTO, index: number) => {
  if (!question.options) {
    question.options = [];
  }
  question.options.splice(index, 0, {
    key: "",
    value: "",
  });
};

/**
 * 删除题目选项
 * @param question
 * @param index
 */
const deleteQuestionOption = (
  question: API.QuestionContentDTO,
  index: number
) => {
  if (!question.options) {
    question.options = [];
  }
  question.options.splice(index, 1);
};

const oldQuestion = ref<API.QuestionVO>();

/**
 * 加载数据
 */
const loadData = async () => {
  if (!props.appId) {
    return;
  }
  const res = await listQuestionVoByPageUsingPost({
    appId: props.appId as any,
    current: 1,
    pageSize: 1,
    sortField: "createTime",
    sortOrder: "descend",
  });
  if (res.data.code === 0 && res.data.data?.records) {
    oldQuestion.value = res.data.data?.records[0];
    if (oldQuestion.value) {
      questionContent.value = oldQuestion.value.questionContent ?? [];
    }
  } else {
    message.error("获取数据失败，" + res.data.message);
  }
};

// 获取旧数据
watchEffect(() => {
  loadData();
});

/**
 * 提交
 */
const handleSubmit = async () => {
  if (!props.appId || !questionContent.value) {
    return;
  }
  let res: any;
  // 如果是修改
  if (oldQuestion.value?.id) {
    res = await editQuestionUsingPost({
      id: oldQuestion.value.id,
      questionContent: questionContent.value,
    });
  } else {
    // 创建
    res = await addQuestionUsingPost({
      appId: props.appId as any,
      questionContent: questionContent.value,
    });
  }
  if (res.data.code === 0) {
    message.success("操作成功，即将跳转到应用详情页");
    setTimeout(() => {
      router.push(`/app/detail/${props.appId}`);
    }, 3000);
  } else {
    message.error("操作失败，" + res.data.message);
  }
};

/**
 * AI 生成题目成功后执行
 */
const onAiGenerateSuccess = (result: API.QuestionContentDTO[]) => {
  message.success(`AI 生成题目成功，生成 ${result.length} 道题目`);
  questionContent.value = [...questionContent.value, ...result];
};

/**
 * AI 生成题目成功后执行（SSE）
 */
const onAiGenerateSuccessSSE = (result: API.QuestionContentDTO) => {
  questionContent.value = [...questionContent.value, result];
};

/**
 * SSE 开始生成
 * @param event
 */
const onSSEStart = (event: any) => {
  message.success("开始生成");
};

/**
 * SSE 生成完毕
 * @param event
 */
const onSSEClose = (event: any) => {
  message.success("生成完毕");
};
</script>

<style scoped>
.questionPage {
  max-width: 1000px;
  margin: 0 auto;
  animation: fadeUp 0.35s ease both;
}

.questionForm {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.appTagBar {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 18px;
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  background: rgba(255, 255, 255, 0.7);
  font-size: 13px;
}

.appTag {
  padding: 2px 9px;
  border-radius: 999px;
  background: var(--brand-50);
  color: var(--brand-700);
  font-size: 11px;
  font-weight: 600;
}

.appTag b {
  color: var(--ink-1);
}

.appTagHint {
  margin-left: auto;
  color: var(--ink-4);
  font-size: 12px;
}

.emptyQuestions {
  padding: 56px 24px;
  border: 1px dashed var(--line-strong);
  border-radius: var(--radius-lg);
  background: rgba(255, 255, 255, 0.55);
  text-align: center;
}

.emptyArt {
  display: grid;
  place-items: center;
  width: 58px;
  height: 58px;
  margin: 0 auto 14px;
  border-radius: 18px;
  background: var(--brand-50);
  color: var(--brand-500);
  font-size: 24px;
}

.emptyQuestions h3 {
  margin: 0 0 6px;
  font-size: 18px;
}

.emptyQuestions p {
  margin: 0 0 18px;
  color: var(--ink-3);
  font-size: 13px;
}

.questionBlock {
  padding: 24px 26px;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  background: rgba(255, 255, 255, 0.94);
  box-shadow: var(--shadow-sm);
  transition: border-color 0.2s ease, box-shadow 0.2s ease;
}

.questionBlock:focus-within {
  border-color: var(--brand-200);
  box-shadow: var(--shadow-md);
}

.qBlockHead {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 18px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--line);
}

.qNo {
  display: grid;
  place-items: center;
  min-width: 42px;
  height: 28px;
  padding: 0 8px;
  border-radius: 8px;
  background: linear-gradient(135deg, var(--brand-500), var(--brand-600));
  color: #fff;
  font-size: 11.5px;
  font-weight: 700;
  letter-spacing: 0.06em;
}

.qBlockHead h3 {
  margin: 0;
  font-size: 16px;
}

.qBlockHead :deep(.arco-space) {
  margin-left: auto;
}

.optionsHead {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin: 8px 0 12px;
}

.optionsHead h4 {
  margin: 0;
  color: var(--ink-2);
  font-size: 13px;
  font-weight: 600;
}

.optionBlock {
  margin-bottom: 12px;
  padding: 14px 16px;
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  background: #fbfbfe;
}

.optionTop {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}

.optKey {
  display: grid;
  place-items: center;
  width: 24px;
  height: 24px;
  border-radius: 7px;
  background: #fff;
  border: 1px solid var(--line-strong);
  color: var(--brand-700);
  font-size: 11px;
  font-weight: 700;
}

.optIndex {
  color: var(--ink-4);
  font-size: 11.5px;
}

.optionActions {
  margin-left: auto;
}

.optionGrid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 16px;
}

.optionGrid :deep(.arco-form-item) {
  margin-bottom: 6px;
}

.submitBar {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 18px 22px;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  background: rgba(255, 255, 255, 0.85);
}

.submitBar span {
  color: var(--ink-4);
  font-size: 12px;
}

@media (max-width: 700px) {
  .questionBlock {
    padding: 18px;
  }

  .qBlockHead {
    flex-wrap: wrap;
  }

  .qBlockHead :deep(.arco-space) {
    width: 100%;
    margin-left: 0;
  }

  .optionGrid {
    grid-template-columns: 1fr;
  }
}
</style>

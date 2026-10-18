<template>
  <a-button type="outline" @click="handleClick">AI 生成题目</a-button>
  <a-drawer
    :width="340"
    :visible="visible"
    @ok="handleOk"
    @cancel="handleCancel"
    unmountOnClose
  >
    <template #title>AI 生成题目</template>
    <div>
      <a-form
        :model="form"
        label-align="left"
        auto-label-width
        @submit="handleSubmit"
      >
        <a-form-item label="应用 id">
          {{ appId }}
        </a-form-item>
        <a-form-item field="questionNumber" label="题目数量">
          <a-input-number
            min="1"
            max="20"
            v-model="form.questionNumber"
            placeholder="请输入题目数量"
          />
        </a-form-item>
        <a-form-item field="optionNumber" label="选项数量">
          <a-input-number
            min="0"
            max="6"
            v-model="form.optionNumber"
            placeholder="请输入选项数量"
          />
        </a-form-item>
        <a-form-item>
          <a-space>
            <a-button
              :loading="submitting"
              type="primary"
              html-type="submit"
              style="width: 120px"
            >
              {{ submitting ? "生成中" : "一键生成" }}
            </a-button>
            <a-button
              :loading="sseSubmitting"
              style="width: 120px"
              @click="handleSSESubmit"
            >
              {{ sseSubmitting ? "生成中" : "生成后逐题推送" }}
            </a-button>
          </a-space>
        </a-form-item>
      </a-form>
    </div>
  </a-drawer>
</template>

<script setup lang="ts">
import { onBeforeUnmount, defineProps, reactive, ref, withDefaults } from "vue";
import API from "@/api";
import myAxios from "@/request";
import { aiGenerateQuestionUsingPost } from "@/api/questionController";
import message from "@arco-design/web-vue/es/message";

interface Props {
  appId: string;
  onSuccess?: (result: API.QuestionContentDTO[]) => void;
  onSSESuccess?: (result: API.QuestionContentDTO) => void;
  onSSEStart?: (event: any) => void;
  onSSEClose?: (event: any) => void;
}

const props = withDefaults(defineProps<Props>(), {
  appId: () => {
    return "";
  },
});

const form = reactive({
  optionNumber: 2,
  questionNumber: 10,
} as API.AiGenerateQuestionRequest);

const visible = ref(false);
const submitting = ref(false);
const sseSubmitting = ref(false);

const handleClick = () => {
  visible.value = true;
};
const handleOk = () => {
  visible.value = false;
};
const handleCancel = () => {
  visible.value = false;
};

/**
 * 提交
 */
const handleSubmit = async () => {
  if (!props.appId || submitting.value || sseSubmitting.value) return;
  submitting.value = true;
  try {
    const res = await aiGenerateQuestionUsingPost({
      appId: props.appId as any,
      ...form,
    });
    if (res.data.code !== 0 || !res.data.data?.length)
      throw new Error(res.data.message || "未生成题目");
    props.onSuccess?.(res.data.data);
    handleCancel();
  } catch (error: any) {
    message.error(error.message || "生成失败，请重试");
  } finally {
    submitting.value = false;
  }
};
let stream: EventSource | undefined;
onBeforeUnmount(() => stream?.close());
const handleSSESubmit = () => {
  if (!props.appId || submitting.value || sseSubmitting.value) return;
  sseSubmitting.value = true;
  const params = new URLSearchParams({
    appId: props.appId,
    optionNumber: String(form.optionNumber),
    questionNumber: String(form.questionNumber),
  });
  stream = new EventSource(
    (myAxios.defaults.baseURL || "") +
      "/api/question/ai_generate/sse?" +
      params,
    { withCredentials: true }
  );
  let first = true;
  const close = (event: Event) => {
    stream?.close();
    sseSubmitting.value = false;
    props.onSSEClose?.(event);
  };
  stream.onmessage = (event) => {
    try {
      if (first) {
        props.onSSEStart?.(event);
        handleCancel();
        first = false;
      }
      props.onSSESuccess?.(JSON.parse(event.data));
    } catch {
      message.error("题目数据格式错误");
      close(event);
    }
  };
  stream.addEventListener("done", close);
  stream.onerror = (event) => {
    message.error("生成连接中断，请检查登录状态后重试");
    close(event);
  };
};
</script>

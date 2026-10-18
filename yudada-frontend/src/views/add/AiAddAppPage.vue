<template>
  <div class="ai-add-app-page">
    <div class="page-header">
      <div>
        <span class="eyebrow">创作</span>
        <h2>AI 创建应用</h2>
        <p>上传一份文档，和 AI 一起把它变成一套可用的题目。</p>
      </div>
      <a-space>
        <a-button
          v-if="questions.length > 0"
          type="primary"
          :loading="saving"
          :disabled="uploading || loading"
          @click="handleSaveApp"
        >
          <template #icon><icon-check /></template>
          保存应用
        </a-button>
        <a-button
          v-if="sessionId"
          :disabled="uploading || loading || saving"
          @click="handleEndSession"
        >
          <template #icon><icon-close /></template>
          结束会话
        </a-button>
      </a-space>
    </div>
    <div class="split-container">
      <!-- 左侧：题目预览区 -->
      <div class="preview-section">
        <div class="section-header">
          <span>题目预览</span>
          <a-tag v-if="questions.length > 0" color="blue">
            {{ questions.length }} 道题目
          </a-tag>
        </div>
        <div class="question-list" v-if="questions.length > 0">
          <a-card
            v-for="(question, index) in questions"
            :key="index"
            class="question-card"
            :bordered="false"
          >
            <div class="question-header">
              <span class="question-number">Q{{ index + 1 }}</span>
              <a-tag :color="getQuestionTypeColor(question.options)">
                {{ getQuestionTypeName(question.options) }}
              </a-tag>
              <a-button type="text" size="small" @click="handleAiModify(index)">
                <template #icon><icon-robot /></template>
                AI 修改
              </a-button>
            </div>
            <div class="question-content">{{ question.title }}</div>
            <div
              class="question-options"
              v-if="question.options && question.options.length > 0"
            >
              <div
                v-for="(option, optIndex) in question.options"
                :key="optIndex"
                class="option-item"
              >
                <span class="option-label">{{ option.key }}.</span>
                <span class="option-text">{{ option.value }}</span>
                <span v-if="option.score !== undefined" class="option-score">
                  ({{ option.score }}分)
                </span>
              </div>
            </div>
          </a-card>
        </div>
        <div class="empty-preview" v-else>
          <a-empty description="上传文档后将在此处显示生成的题目">
            <template #image>
              <icon-file size="64" />
            </template>
          </a-empty>
        </div>
      </div>

      <!-- 右侧：AI 聊天室 -->
      <div class="chat-section">
        <div class="section-header">
          <span>AI 助手</span>
          <a-tag v-if="sessionId" color="green" size="small">已连接</a-tag>
        </div>
        <div class="chat-container">
          <div class="chat-messages" ref="chatContainerRef">
            <div v-if="!hasUploaded" class="upload-state">
              <div class="upload-tip">
                <icon-robot size="48" />
                <p>请上传 PDF 或文档文件，AI 将为您生成题目</p>
              </div>
              <a-form :model="uploadForm" layout="vertical" class="upload-form">
                <a-form-item field="appName" label="应用名称（选填）">
                  <a-input
                    v-model="uploadForm.appName"
                    placeholder="请输入应用名称，AI 将生成更贴合的题目"
                    allow-clear
                  />
                </a-form-item>
                <a-form-item field="appDesc" label="应用描述（选填）">
                  <a-textarea
                    v-model="uploadForm.appDesc"
                    placeholder="请输入应用描述，帮助 AI 更好地理解您的需求"
                    :max-length="200"
                    show-word-limit
                    :rows="2"
                  />
                </a-form-item>
              </a-form>
              <a-upload
                draggable
                :limit="1"
                accept=".pdf,.doc,.docx,.txt"
                :auto-upload="false"
                :show-file-list="false"
                :loading="uploading"
                @change="handleFileChange"
              >
                <template #upload-button>
                  <div class="upload-area">
                    <icon-upload size="32" />
                    <span>点击或拖拽文件到此处上传</span>
                    <span class="upload-hint">支持 PDF、Word、TXT 格式</span>
                  </div>
                </template>
              </a-upload>
            </div>
            <template v-else>
              <!-- 应用信息展示 -->
              <div
                v-if="uploadForm.appName || uploadForm.appDesc"
                class="app-info-card"
              >
                <div v-if="uploadForm.appName" class="app-info-item">
                  <span class="app-info-label">应用名称：</span>
                  <span class="app-info-value">{{ uploadForm.appName }}</span>
                </div>
                <div v-if="uploadForm.appDesc" class="app-info-item">
                  <span class="app-info-label">应用描述：</span>
                  <span class="app-info-value">{{ uploadForm.appDesc }}</span>
                </div>
              </div>
              <div
                v-for="(msg, index) in messages"
                :key="index"
                :class="['message-item', msg.role === 'user' ? 'user' : 'ai']"
              >
                <div class="message-avatar">
                  <icon-user v-if="msg.role === 'user'" size="20" />
                  <icon-robot v-else size="20" />
                </div>
                <div class="message-content">
                  <div class="message-text">{{ msg.content }}</div>
                </div>
              </div>
              <div v-if="loading" class="loading-indicator">
                <a-spin size="small" />
                <span>AI 正在思考...</span>
              </div>
            </template>
          </div>
          <div class="chat-input" v-if="hasUploaded">
            <a-input
              v-model="inputMessage"
              placeholder="输入题目修改要求..."
              @press-enter="sendMessage"
              allow-clear
            >
              <template #append>
                <a-button
                  type="primary"
                  @click="sendMessage"
                  :loading="loading"
                >
                  <icon-send />
                </a-button>
              </template>
            </a-input>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, nextTick, watch } from "vue";
import {
  IconFile,
  IconUpload,
  IconRobot,
  IconUser,
  IconSend,
  IconCheck,
  IconClose,
} from "@arco-design/web-vue/es/icon";
import { Message } from "@arco-design/web-vue";
import API from "@/api";
import { useRouter } from "vue-router";
import { useLoginUserStore } from "@/store/userStore";
import {
  createSessionUsingPost,
  deleteSessionUsingPost,
  generateExamUsingPost,
  getExamResultUsingGet,
  modifyQuestionUsingPost,
  saveExamUsingPost,
} from "@/api/examController";
type QuestionOption = API.Option;
const router = useRouter();
const STORAGE_KEY = "ai_exam_data:" + useLoginUserStore().loginUser.id;
const uploadForm = ref({ appName: "", appDesc: "" });
const questions = ref<API.QuestionContentDTO[]>([]);
const messages = ref<{ role: string; content: string }[]>([]);
const inputMessage = ref(""),
  sessionId = ref("");
const loading = ref(false),
  uploading = ref(false),
  saving = ref(false),
  hasUploaded = ref(false);
const chatContainerRef = ref<HTMLElement>();
let currentModifyIndex: number | null = null;
const saveToStorage = () => {
  if (sessionId.value && questions.value.length)
    sessionStorage.setItem(
      STORAGE_KEY,
      JSON.stringify({
        sessionId: sessionId.value,
        uploadForm: uploadForm.value,
      })
    );
};
const createSession = async () => {
  const res = await createSessionUsingPost();
  if (res.data.code !== 0 || !res.data.data)
    throw new Error(res.data.message || "创建会话失败");
  sessionId.value = res.data.data;
};
onMounted(async () => {
  try {
    const saved = sessionStorage.getItem(STORAGE_KEY);
    if (saved) {
      try {
        const draft = JSON.parse(saved);
        const res = await getExamResultUsingGet(draft.sessionId);
        if (res.data.code === 0 && res.data.data?.length) {
          sessionId.value = draft.sessionId;
          questions.value = res.data.data;
          uploadForm.value = draft.uploadForm;
          hasUploaded.value = true;
          messages.value = [
            { role: "ai", content: "已从服务器恢复题目草稿。" },
          ];
          return;
        }
      } catch {
        /* 失效草稿重新创建 */
      }
      sessionStorage.removeItem(STORAGE_KEY);
    }
    await createSession();
  } catch (error: any) {
    Message.error(error.message || "连接服务器失败");
  }
});
watch([questions, uploadForm], saveToStorage, { deep: true });
const getQuestionTypeName = () => "单选";
const getQuestionTypeColor = () => "blue";
const scrollToBottom = async () => {
  await nextTick();
  if (chatContainerRef.value)
    chatContainerRef.value.scrollTop = chatContainerRef.value.scrollHeight;
};
const handleFileChange = async (fileObj: any) => {
  if (uploading.value || loading.value || saving.value) return;
  const file: File | undefined = Array.isArray(fileObj)
    ? fileObj[0]?.file
    : fileObj?.file;
  if (!file) return;
  if (file.size > 10 * 1024 * 1024 || !/\.(pdf|docx?|txt)$/i.test(file.name)) {
    Message.warning("请上传 10MB 以内的 PDF、Word 或 TXT");
    return;
  }
  uploading.value = true;
  try {
    if (!sessionId.value) await createSession();
    hasUploaded.value = true;
    messages.value.push(
      { role: "user", content: "上传了文件：" + file.name },
      { role: "ai", content: "正在分析文档并生成题目，请稍候..." }
    );
    scrollToBottom();
    const res = await generateExamUsingPost(
      file,
      sessionId.value,
      uploadForm.value.appName,
      uploadForm.value.appDesc
    );
    if (res.data.code !== 0 || !res.data.data?.length) {
      if (res.data.code === 40400) {
        sessionId.value = "";
        sessionStorage.removeItem(STORAGE_KEY);
      }
      throw new Error(res.data.message || "生成失败");
    }
    questions.value = res.data.data;
    messages.value.push({
      role: "ai",
      content:
        "已生成 " + questions.value.length + " 道单选题。可选择题目继续修改。",
    });
    saveToStorage();
  } catch (error: any) {
    Message.error(error.message || "上传失败");
    hasUploaded.value = questions.value.length > 0;
  } finally {
    uploading.value = false;
    scrollToBottom();
  }
};
const handleAiModify = (index: number) => {
  currentModifyIndex = index;
  inputMessage.value = "修改第 " + (index + 1) + " 题：";
};
const sendMessage = async () => {
  if (
    !inputMessage.value.trim() ||
    loading.value ||
    uploading.value ||
    saving.value
  )
    return;
  const prompt = inputMessage.value.trim();
  const parsed = /^修改第\s*(\d+)\s*题/.exec(prompt);
  const index = parsed ? Number(parsed[1]) - 1 : currentModifyIndex;
  if (index === null || index < 0 || index >= questions.value.length) {
    Message.info("请先选择左侧需要修改的题目");
    return;
  }
  loading.value = true;
  inputMessage.value = "";
  messages.value.push({ role: "user", content: prompt });
  scrollToBottom();
  try {
    const res = await modifyQuestionUsingPost(
      sessionId.value,
      index + 1,
      prompt
    );
    if (res.data.code !== 0 || !res.data.data)
      throw new Error(res.data.message || "修改失败");
    questions.value = res.data.data;
    currentModifyIndex = null;
    messages.value.push({ role: "ai", content: "题目已修改，预览区已更新。" });
    saveToStorage();
  } catch (error: any) {
    Message.error(error.message || "修改失败");
  } finally {
    loading.value = false;
    scrollToBottom();
  }
};
const handleSaveApp = async () => {
  if (
    saving.value ||
    loading.value ||
    uploading.value ||
    !questions.value.length
  )
    return;
  const name =
    uploadForm.value.appName.trim() ||
    window.prompt("请输入应用名称：")?.trim();
  if (!name) return;
  saving.value = true;
  try {
    const res = await saveExamUsingPost(
      sessionId.value,
      name,
      uploadForm.value.appDesc,
      0,
      0
    );
    if (res.data.code !== 0 || !res.data.data)
      throw new Error(res.data.message || "保存失败");
    sessionStorage.removeItem(STORAGE_KEY);
    Message.success("应用和评分规则已保存，等待审核");
    await router.push("/app/detail/" + res.data.data);
  } catch (error: any) {
    Message.error(error.message || "保存失败");
  } finally {
    saving.value = false;
  }
};
const handleEndSession = async () => {
  if (loading.value || uploading.value || saving.value) return;
  try {
    if (sessionId.value) {
      const res = await deleteSessionUsingPost(sessionId.value);
      if (res.data.code !== 0 && res.data.code !== 40400)
        throw new Error(res.data.message || "结束会话失败");
    }
    sessionId.value = "";
    questions.value = [];
    messages.value = [];
    hasUploaded.value = false;
    currentModifyIndex = null;
    inputMessage.value = "";
    sessionStorage.removeItem(STORAGE_KEY);
    await createSession();
    Message.success("已创建新会话");
  } catch (error: any) {
    Message.error(error.message || "创建会话失败");
  }
};
</script>

<style scoped>
.ai-add-app-page {
  height: calc(100vh - 250px);
  min-height: 600px;
  display: flex;
  flex-direction: column;
  padding: 0;
  background: transparent;
}

.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 20px;
}

.page-header h2 {
  margin: 6px 0 0;
  font-size: 30px;
  font-weight: 700;
  letter-spacing: -0.03em;
  color: var(--ink-1);
}

.page-header p {
  margin: 6px 0 0;
  color: var(--ink-3);
  font-size: 13.5px;
}

.split-container {
  flex: 1;
  display: flex;
  gap: 20px;
  min-height: 0;
}

.preview-section {
  flex: 3;
  background: rgba(255, 255, 255, 0.92);
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  box-shadow: var(--shadow-sm);
}

.chat-section {
  flex: 2;
  background: rgba(255, 255, 255, 0.92);
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  box-shadow: var(--shadow-sm);
}

.section-header {
  padding: 16px 20px;
  border-bottom: 1px solid var(--line);
  background: #fbfbfe;
  font-weight: 700;
  font-size: 15px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.question-list {
  flex: 1;
  overflow-y: auto;
  padding: 16px;
}

.question-card {
  margin-bottom: 14px;
  border-radius: var(--radius-md);
  background: #fbfbfe;
  border: 1px solid var(--line);
  transition: box-shadow 0.2s, border-color 0.2s;
}

.question-card:hover {
  border-color: var(--brand-200);
  box-shadow: var(--shadow-sm);
}

.question-header {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}

.question-number {
  font-weight: 600;
  color: var(--color-primary);
}

.question-content {
  font-size: 15px;
  line-height: 1.6;
  color: var(--color-text-1);
  margin-bottom: 16px;
}

.question-options {
  background: var(--color-fill-1);
  padding: 12px;
  border-radius: 6px;
}

.option-item {
  display: flex;
  align-items: center;
  padding: 8px 0;
  border-bottom: 1px dashed var(--color-border-2);
}

.option-item:last-child {
  border-bottom: none;
}

.option-label {
  font-weight: 500;
  margin-right: 8px;
  color: var(--color-text-2);
}

.option-text {
  flex: 1;
}

.option-score {
  color: var(--color-primary);
  font-weight: 500;
}

.empty-preview {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
}

.chat-container {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.chat-messages {
  flex: 1;
  overflow-y: auto;
  padding: 16px;
}

.upload-state {
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 24px;
}

.upload-tip {
  text-align: center;
  color: var(--color-text-2);
}

.upload-tip p {
  margin-top: 12px;
  font-size: 14px;
}

.upload-area {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 32px;
  border: 2px dashed var(--brand-200);
  border-radius: var(--radius-md);
  background: var(--brand-50);
  cursor: pointer;
  transition: all 0.2s;
}

.upload-area:hover {
  border-color: var(--brand-400);
  background: var(--brand-100);
}

.upload-area span {
  margin-top: 8px;
  color: var(--color-text-2);
}

.upload-hint {
  font-size: 12px !important;
  color: var(--color-text-3) !important;
}

.upload-form {
  width: 100%;
  max-width: 400px;
  margin-bottom: 16px;
}

.message-item {
  display: flex;
  gap: 12px;
  margin-bottom: 16px;
}

.message-item.user {
  flex-direction: row-reverse;
}

.message-avatar {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.message-item.user .message-avatar {
  background: var(--color-primary-light-1);
  color: var(--color-primary);
}

.message-item.ai .message-avatar {
  background: var(--color-success-light-1);
  color: var(--color-success);
}

.message-content {
  max-width: 80%;
}

.message-text {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  padding: 12px 16px;
  border-radius: 12px;
  font-size: 14px;
  line-height: 1.6;
}

.message-item.user .message-text {
  background: var(--color-primary);
  color: #fff;
  border-bottom-right-radius: 4px;
}

.message-item.ai .message-text {
  background: var(--color-fill-2);
  color: var(--color-text-1);
  border-bottom-left-radius: 4px;
}

.loading-indicator {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 0;
  color: var(--color-text-3);
  font-size: 13px;
}

.chat-input {
  padding: 16px;
  border-top: 1px solid var(--color-border-2);
}

.app-info-card {
  background: linear-gradient(135deg, var(--brand-50) 0%, #edfaf7 100%);
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  padding: 16px;
  margin-bottom: 16px;
}

.app-info-item {
  display: flex;
  align-items: flex-start;
  margin-bottom: 8px;
}

.app-info-item:last-child {
  margin-bottom: 0;
}

.app-info-label {
  color: var(--color-text-2);
  font-size: 13px;
  white-space: nowrap;
  margin-right: 8px;
}

.app-info-value {
  color: var(--color-text-1);
  font-size: 14px;
  word-break: break-word;
}
</style>

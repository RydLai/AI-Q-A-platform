<template>
  <div id="appDetailPage" class="detailPage">
    <router-link to="/" class="backLink">← 返回应用广场</router-link>

    <article class="detailCard">
      <div class="detailMain">
        <div class="badges">
          <a-tag color="arcoblue">{{ typeLabel }}</a-tag>
          <a-tag :color="data.scoringStrategy === 1 ? 'purple' : 'gray'">{{
            strategyLabel
          }}</a-tag>
        </div>

        <h1>{{ data.appName || "未命名应用" }}</h1>
        <p class="desc">{{ data.appDesc || "这个应用还没有写下介绍。" }}</p>

        <dl class="meta">
          <div class="metaItem">
            <dt>作者</dt>
            <dd>
              <a-avatar :size="26" :image-url="data.user?.userAvatar">
                {{ authorInitial }}
              </a-avatar>
              <span>{{ data.user?.userName ?? "无名" }}</span>
            </dd>
          </div>
          <div class="metaItem">
            <dt>创建时间</dt>
            <dd>{{ createdText }}</dd>
          </div>
          <div class="metaItem">
            <dt>应用编号</dt>
            <dd>#{{ id }}</dd>
          </div>
        </dl>

        <div class="actions">
          <a-button type="primary" size="large" @click="goAnswer">
            开始答题
          </a-button>
          <a-button size="large" @click="doShare">
            <template #icon><icon-share-internal /></template>
            分享应用
          </a-button>

          <a-dropdown v-if="isMy" trigger="click" position="br">
            <a-button size="large">
              管理应用
              <template #icon><icon-settings /></template>
            </a-button>
            <template #content>
              <a-doption @click="router.push(`/add/question/${id}`)">
                设置题目
              </a-doption>
              <a-doption @click="router.push(`/add/scoring_result/${id}`)">
                设置评分
              </a-doption>
              <a-doption @click="router.push(`/add/app/${id}`)">
                修改应用
              </a-doption>
            </template>
          </a-dropdown>
        </div>
      </div>

      <div class="detailCover" :class="{ fallback: imageBroken || !data.appIcon }">
        <img
          v-if="data.appIcon && !imageBroken"
          :src="data.appIcon"
          :alt="data.appName"
          @error="imageBroken = true"
        />
        <span v-else class="coverInitial">{{ initial }}</span>
        <span class="coverBadge">AI 出题 · 即时评分</span>
      </div>
    </article>

    <section class="howItWorks">
      <div class="step">
        <span class="stepNo">01</span>
        <h3>阅读题目</h3>
        <p>根据应用设定逐题作答，随时可以回看上一题。</p>
      </div>
      <div class="step">
        <span class="stepNo">02</span>
        <h3>提交答案</h3>
        <p>全部完成后一键提交，由自定义规则或 AI 给出评分。</p>
      </div>
      <div class="step">
        <span class="stepNo">03</span>
        <h3>查看结果</h3>
        <p>得到专属结果、得分与建议，也可以分享给朋友。</p>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watchEffect } from "vue";
import API from "@/api";
import { getAppVoByIdUsingGet } from "@/api/appController";
import message from "@arco-design/web-vue/es/message";
import { APP_SCORING_STRATEGY_MAP, APP_TYPE_MAP } from "@/constant/app";
import { withDefaults, defineProps } from "vue";
import { useRouter } from "vue-router";
import { dayjs } from "@arco-design/web-vue/es/_utils/date";
import { useLoginUserStore } from "@/store/userStore";
import {
  IconSettings,
  IconShareInternal,
} from "@arco-design/web-vue/es/icon";

interface Props {
  id: string;
}

const props = withDefaults(defineProps<Props>(), {
  id: () => {
    return "";
  },
});
const router = useRouter();
const imageBroken = ref(false);
const doShare = async () => {
  const url =
    window.location.origin + router.resolve("/app/detail/" + props.id).href;
  try {
    await navigator.clipboard.writeText(url);
    message.success("应用链接已复制");
  } catch {
    window.prompt("复制应用链接", url);
  }
};
// 初始化搜索条件（不应该被修改）

const data = ref<API.AppVO>({});

// 获取登录用户
const loginUserStore = useLoginUserStore();
const loginUserId = computed(() => loginUserStore.loginUser?.id);
// 判断是否为本人创建 computed有值变更时重新计算
const isMy = computed(() => {
  return (
    loginUserId.value && String(loginUserId.value) === String(data.value.userId)
  );
});
const typeLabel = computed(
  () => APP_TYPE_MAP[data.value.appType as number] || "答题应用"
);
const strategyLabel = computed(
  () => APP_SCORING_STRATEGY_MAP[data.value.scoringStrategy as number] || "智能评分"
);
const initial = computed(() =>
  (data.value.appName ?? "?").trim().charAt(0).toUpperCase()
);
const authorInitial = computed(() =>
  (data.value.user?.userName ?? "匿").trim().charAt(0).toUpperCase()
);
const createdText = computed(() =>
  data.value.createTime
    ? dayjs(data.value.createTime).format("YYYY-MM-DD HH:mm")
    : "—"
);
const goAnswer = () => {
  router.push(`/answer/do/${props.id}`);
};
/**
 * 加载数据
 */
const loadData = async () => {
  if (!props.id) {
    return;
  }
  const res = await getAppVoByIdUsingGet({
    id: props.id as any,
  });
  if (res.data.code === 0) {
    data.value = res.data.data as any;
  } else {
    message.error("获取数据失败，" + res.data.message);
  }
};

watchEffect(() => {
  loadData();
});
</script>

<style scoped>
.detailPage {
  max-width: 1080px;
  margin: 0 auto;
}

.backLink {
  display: inline-flex;
  margin-bottom: 18px;
  color: var(--ink-3);
  font-size: 13px;
  text-decoration: none;
}

.backLink:hover {
  color: var(--brand-600);
}

.detailCard {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(0, 0.85fr);
  gap: 40px;
  padding: 40px;
  border: 1px solid var(--line);
  border-radius: var(--radius-xl);
  background: rgba(255, 255, 255, 0.9);
  box-shadow: var(--shadow-lg);
  animation: fadeUp 0.4s ease both;
}

.badges {
  display: flex;
  gap: 8px;
  margin-bottom: 16px;
}

.detailMain h1 {
  margin: 0 0 12px;
  font-size: clamp(28px, 3.4vw, 40px);
  line-height: 1.22;
  letter-spacing: -0.035em;
}

.desc {
  margin: 0 0 26px;
  color: var(--ink-2);
  font-size: 15px;
  line-height: 1.85;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.meta {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
  margin: 0 0 30px;
  padding: 20px;
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  background: #fbfbfe;
}

.metaItem dt {
  color: var(--ink-4);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.12em;
  text-transform: uppercase;
}

.metaItem dd {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 8px 0 0;
  color: var(--ink-1);
  font-size: 13px;
  font-weight: 500;
  min-width: 0;
}

.actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.detailCover {
  position: relative;
  display: grid;
  place-items: center;
  min-height: 320px;
  overflow: hidden;
  border-radius: var(--radius-lg);
  background: linear-gradient(150deg, var(--brand-100), #e6f8f4);
  box-shadow: inset 0 0 0 1px rgba(255, 255, 255, 0.6);
}

.detailCover img {
  width: 100%;
  height: 100%;
  max-height: 420px;
  object-fit: cover;
}

.detailCover.fallback {
  background:
    radial-gradient(90% 90% at 20% 10%, rgba(255, 255, 255, 0.35), transparent 60%),
    linear-gradient(150deg, #7059fa, #9b7bff 48%, #3fcab6);
}

.coverInitial {
  color: rgba(255, 255, 255, 0.95);
  font-size: 92px;
  font-weight: 800;
  letter-spacing: -0.05em;
  text-shadow: 0 12px 40px rgba(30, 20, 90, 0.3);
}

.coverBadge {
  position: absolute;
  left: 16px;
  bottom: 16px;
  padding: 6px 13px;
  border-radius: 999px;
  background: rgba(20, 16, 50, 0.42);
  color: #fff;
  font-size: 11.5px;
  font-weight: 500;
  letter-spacing: 0.04em;
  backdrop-filter: blur(8px);
}

.howItWorks {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 18px;
  margin-top: 24px;
}

.step {
  padding: 24px;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  background: rgba(255, 255, 255, 0.62);
  transition: background 0.2s ease, transform 0.2s ease;
}

.step:hover {
  background: #fff;
  transform: translateY(-2px);
}

.stepNo {
  color: var(--brand-400);
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.18em;
}

.step h3 {
  margin: 10px 0 6px;
  font-size: 16px;
}

.step p {
  margin: 0;
  color: var(--ink-3);
  font-size: 13px;
  line-height: 1.75;
}

@media (max-width: 900px) {
  .detailCard {
    grid-template-columns: 1fr;
    padding: 26px;
    gap: 26px;
  }

  .detailCover {
    order: -1;
    min-height: 220px;
    max-height: 260px;
  }

  .howItWorks {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 560px) {
  .meta {
    grid-template-columns: 1fr;
    gap: 12px;
  }

  .detailCard {
    padding: 20px;
    border-radius: var(--radius-lg);
  }
}
</style>

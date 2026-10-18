<template>
  <div id="answerResultPage" class="resultPage">
    <section class="resultHero">
      <div class="scoreRing" :style="{ '--p': `${scorePercent}%` }">
        <div class="ringInner">
          <b>{{ scoreText }}</b>
          <span>得分</span>
        </div>
      </div>

      <div class="resultMain">
        <span class="eyebrow">答题完成</span>
        <h1>{{ data.resultName || "结果生成中…" }}</h1>
        <p class="resultDesc">{{ data.resultDesc || "稍候即可查看本次作答的详细结果。" }}</p>

        <div class="chips">
          <span>{{ APP_TYPE_MAP[data.appType as number] || "答题应用" }}</span>
          <span>{{ APP_SCORING_STRATEGY_MAP[data.scoringStrategy as number] || "智能评分" }}</span>
          <span>{{ createdText }}</span>
        </div>

        <div class="actions">
          <a-button type="primary" size="large" @click="goAgain">
            再去答题
            <template #icon><icon-thunderbolt /></template>
          </a-button>
          <a-button size="large" @click="router.push('/answer/my')">
            我的答题
          </a-button>
        </div>
      </div>

      <div class="resultArt">
        <img
          v-if="data.resultPicture"
          :src="data.resultPicture"
          :alt="data.resultName"
        />
        <span v-else class="artEmoji">🏆</span>
      </div>
    </section>

    <section class="detailGrid">
      <a-card title="本次作答">
        <div v-if="choiceList.length" class="choiceList">
          <span v-for="(choice, index) in choiceList" :key="index" class="choice">
            <i>第 {{ index + 1 }} 题</i>
            <b>{{ choice }}</b>
          </span>
        </div>
        <a-empty v-else description="没有记录到作答选项" />
      </a-card>

      <a-card title="记录信息">
        <dl class="infoList">
          <div>
            <dt>应用编号</dt>
            <dd>#{{ data.appId ?? "—" }}</dd>
          </div>
          <div>
            <dt>结果编号</dt>
            <dd>{{ data.resultId ?? "—" }}</dd>
          </div>
          <div>
            <dt>答题人</dt>
            <dd class="authorCell">
              <a-avatar :size="22" :image-url="data.user?.userAvatar">
                {{ authorInitial }}
              </a-avatar>
              {{ data.user?.userName ?? "匿名用户" }}
            </dd>
          </div>
          <div>
            <dt>答题时间</dt>
            <dd>{{ createdText }}</dd>
          </div>
        </dl>
      </a-card>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, defineProps, ref, watchEffect, withDefaults } from "vue";
import API from "@/api";
import { getUserAnswerVoByIdUsingGet } from "@/api/userAnswerController";
import message from "@arco-design/web-vue/es/message";
import { useRouter } from "vue-router";
import { dayjs } from "@arco-design/web-vue/es/_utils/date";
import {
  APP_SCORING_STRATEGY_MAP,
  APP_TYPE_MAP,
} from "../../constant/app";
import { IconThunderbolt } from "@arco-design/web-vue/es/icon";

interface Props {
  id: string;
}

const props = withDefaults(defineProps<Props>(), {
  id: () => {
    return "";
  },
});

const router = useRouter();

const data = ref<API.UserAnswerVO>({});

const scorePercent = computed(() => {
  const score = Number(data.value.resultScore);
  if (!Number.isFinite(score)) return 0;
  return Math.max(0, Math.min(100, score));
});

const scoreText = computed(() =>
  data.value.resultScore === undefined || data.value.resultScore === null
    ? "—"
    : data.value.resultScore
);

const choiceList = computed(() => {
  const choices = data.value.choices as any;
  if (!choices) return [];
  if (Array.isArray(choices)) return choices;
  if (typeof choices === "string") return [choices];
  return [];
});

const createdText = computed(() =>
  data.value.createTime
    ? dayjs(data.value.createTime).format("YYYY-MM-DD HH:mm")
    : "—"
);

const authorInitial = computed(() =>
  (data.value.user?.userName ?? "匿").trim().charAt(0).toUpperCase()
);

const goAgain = () => {
  if (data.value.appId) {
    router.push(`/answer/do/${data.value.appId}`);
  }
};

/**
 * 加载数据
 */
const loadData = async () => {
  if (!props.id) {
    return;
  }
  const res = await getUserAnswerVoByIdUsingGet({
    id: props.id as any,
  });
  if (res.data.code === 0) {
    data.value = res.data.data as any;
  } else {
    message.error("获取数据失败，" + res.data.message);
  }
};

/**
 * 监听 searchParams 变量，改变时触发数据的重新加载
 */
watchEffect(() => {
  loadData();
});
</script>

<style scoped>
.resultPage {
  max-width: 1000px;
  margin: 0 auto;
}

.resultHero {
  position: relative;
  display: grid;
  grid-template-columns: 160px minmax(0, 1fr) 220px;
  gap: 34px;
  align-items: center;
  padding: 40px;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: var(--radius-xl);
  background:
    radial-gradient(90% 140% at 0% 0%, rgba(139, 125, 255, 0.18), transparent 55%),
    rgba(255, 255, 255, 0.92);
  box-shadow: var(--shadow-lg);
  animation: fadeUp 0.4s ease both;
}

.scoreRing {
  position: relative;
  display: grid;
  place-items: center;
  width: 150px;
  height: 150px;
  border-radius: 50%;
  background: conic-gradient(
    var(--brand-500) var(--p, 0%),
    var(--brand-50) var(--p, 0%)
  );
}

.scoreRing::before {
  content: "";
  position: absolute;
  inset: 10px;
  border-radius: 50%;
  background: #fff;
  box-shadow: inset 0 2px 8px rgba(23, 22, 31, 0.05);
}

.ringInner {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.ringInner b {
  font-size: 40px;
  line-height: 1;
  letter-spacing: -0.04em;
  color: var(--brand-700);
}

.ringInner span {
  margin-top: 4px;
  color: var(--ink-4);
  font-size: 11.5px;
  letter-spacing: 0.16em;
}

.resultMain h1 {
  margin: 8px 0 10px;
  font-size: clamp(26px, 3.2vw, 36px);
  line-height: 1.25;
  letter-spacing: -0.03em;
}

.resultDesc {
  margin: 0;
  max-width: 520px;
  color: var(--ink-2);
  font-size: 14.5px;
  line-height: 1.85;
  white-space: pre-wrap;
}

.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 20px 0 24px;
}

.chips span {
  padding: 4px 12px;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: #fff;
  color: var(--ink-2);
  font-size: 11.5px;
}

.actions {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.resultArt {
  display: grid;
  place-items: center;
  min-height: 190px;
  border-radius: var(--radius-lg);
  background:
    radial-gradient(80% 80% at 30% 20%, #fff8e8, transparent 70%),
    linear-gradient(150deg, #fff3e2, #f2fbff);
  border: 1px solid var(--line);
  overflow: hidden;
}

.resultArt img {
  width: 100%;
  height: 100%;
  max-height: 240px;
  object-fit: cover;
}

.artEmoji {
  font-size: 68px;
  filter: drop-shadow(0 10px 18px rgba(210, 150, 40, 0.35));
}

.detailGrid {
  display: grid;
  grid-template-columns: minmax(0, 1.1fr) minmax(0, 0.9fr);
  gap: 18px;
  margin-top: 20px;
}

.choiceList {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.choice {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 14px;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: #fbfbfe;
}

.choice i {
  color: var(--ink-4);
  font-size: 11px;
  font-style: normal;
}

.choice b {
  color: var(--brand-700);
  font-size: 13px;
}

.infoList {
  margin: 0;
}

.infoList > div {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 10px 0;
  border-bottom: 1px dashed var(--line);
  font-size: 13px;
}

.infoList > div:last-child {
  border-bottom: none;
}

.infoList dt {
  color: var(--ink-3);
}

.infoList dd {
  margin: 0;
  color: var(--ink-1);
  font-weight: 500;
  overflow-wrap: anywhere;
}

.authorCell {
  display: flex;
  align-items: center;
  gap: 8px;
}

@media (max-width: 900px) {
  .resultHero {
    grid-template-columns: 1fr;
    justify-items: start;
    padding: 26px;
    gap: 22px;
  }

  .scoreRing {
    width: 118px;
    height: 118px;
  }

  .ringInner b {
    font-size: 32px;
  }

  .resultArt {
    display: none;
  }

  .detailGrid {
    grid-template-columns: 1fr;
  }
}
</style>

<template>
  <article
    class="appCard"
    role="link"
    tabindex="0"
    :aria-label="`查看应用：${app.appName ?? '未命名应用'}`"
    @click="doCardClick"
    @keydown.enter="doCardClick"
    @keydown.space.prevent="doCardClick"
  >
    <div class="cover">
      <img
        v-if="app.appIcon"
        class="coverImg"
        :alt="app.appName"
        :src="app.appIcon"
        loading="lazy"
      />
      <div v-else class="coverFallback">
        <span>{{ initial }}</span>
      </div>
      <span class="typePill">{{ typeLabel }}</span>
      <span class="coverShine" aria-hidden="true" />
    </div>

    <div class="body">
      <h3 class="title">{{ app.appName || "未命名应用" }}</h3>
      <p class="desc">{{ app.appDesc || "这个应用还没有写下介绍。" }}</p>
    </div>

    <footer class="foot">
      <div class="author">
        <a-avatar :size="22" :image-url="app.user?.userAvatar">
          {{ authorInitial }}
        </a-avatar>
        <span>{{ app.user?.userName ?? "匿名用户" }}</span>
      </div>
      <span class="go">
        开始答题
        <icon-right />
      </span>
    </footer>
  </article>
</template>

<script setup lang="ts">
import { computed } from "vue";
import { IconRight } from "@arco-design/web-vue/es/icon";
import API from "@/api";
import { withDefaults, defineProps } from "vue";
import { useRouter } from "vue-router";
import { APP_TYPE_MAP } from "@/constant/app";

interface Props {
  app: API.AppVO;
}

const props = withDefaults(defineProps<Props>(), {
  app: () => {
    return {};
  },
});
const router = useRouter();
const doCardClick = () => {
  router.push(`/app/detail/${props.app.id}`);
};

const initial = computed(() =>
  (props.app.appName ?? "?").trim().charAt(0).toUpperCase()
);
const authorInitial = computed(() =>
  (props.app.user?.userName ?? "匿").trim().charAt(0).toUpperCase()
);
const typeLabel = computed(
  () => APP_TYPE_MAP[props.app.appType as number] || "答题应用"
);
</script>

<style scoped>
.appCard {
  display: flex;
  flex-direction: column;
  height: 100%;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  background: rgba(255, 255, 255, 0.94);
  box-shadow: var(--shadow-sm);
  cursor: pointer;
  transition: transform 0.25s cubic-bezier(0.2, 0.8, 0.2, 1),
    box-shadow 0.25s ease, border-color 0.25s ease;
}

.appCard:hover {
  transform: translateY(-6px);
  border-color: var(--brand-200);
  box-shadow: var(--shadow-lg);
}

.appCard:focus-visible {
  outline: 2px solid var(--brand-500);
  outline-offset: 3px;
}

.cover {
  position: relative;
  height: 160px;
  flex-shrink: 0;
  overflow: hidden;
  background: linear-gradient(135deg, var(--brand-100), #e8f7f4);
}

.coverImg {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  transition: transform 0.5s cubic-bezier(0.2, 0.8, 0.2, 1);
}

.appCard:hover .coverImg {
  transform: scale(1.06);
}

.coverFallback {
  display: grid;
  place-items: center;
  width: 100%;
  height: 100%;
  background: linear-gradient(135deg, #7a66fb 0%, #a48bff 46%, #4fd1bd 100%);
  color: rgba(255, 255, 255, 0.94);
  font-size: 46px;
  font-weight: 700;
  letter-spacing: -0.03em;
}

.coverShine {
  position: absolute;
  inset: 0;
  background: linear-gradient(
    180deg,
    rgba(20, 16, 60, 0) 45%,
    rgba(20, 16, 60, 0.24) 100%
  );
  pointer-events: none;
}

.typePill {
  position: absolute;
  top: 12px;
  left: 12px;
  padding: 3px 11px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.88);
  color: var(--brand-700);
  font-size: 11.5px;
  font-weight: 600;
  letter-spacing: 0.02em;
  backdrop-filter: blur(8px);
  box-shadow: 0 2px 8px rgba(23, 22, 31, 0.08);
}

.body {
  flex: 1;
  padding: 16px 18px 10px;
}

.title {
  margin: 0 0 6px;
  font-size: 16.5px;
  font-weight: 700;
  line-height: 1.45;
  color: var(--ink-1);
  display: -webkit-box;
  -webkit-line-clamp: 1;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.desc {
  margin: 0;
  color: var(--ink-3);
  font-size: 13px;
  line-height: 1.7;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 44px;
}

.foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 10px 18px 15px;
}

.author {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  color: var(--ink-3);
  font-size: 12px;
}

.author span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.go {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  color: var(--brand-600);
  font-size: 12.5px;
  font-weight: 600;
  opacity: 0;
  transform: translateX(-4px);
  transition: opacity 0.22s ease, transform 0.22s ease;
}

.appCard:hover .go {
  opacity: 1;
  transform: translateX(0);
}

@media (hover: none) {
  .go {
    opacity: 1;
    transform: none;
  }
}
</style>

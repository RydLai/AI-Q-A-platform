<template>
  <div id="addAppPage" class="formPage">
    <PageHeader
      eyebrow="创作"
      :title="id ? '修改应用' : '创建应用'"
      description="填写基础信息，保存后即可配置题目与评分规则。"
    >
      <a-button @click="router.push(id ? `/app/detail/${id}` : '/')">
        取消
      </a-button>
    </PageHeader>

    <div class="formCard">
      <div class="formAside">
        <span class="asideIcon">✦</span>
        <h3>{{ id ? "更新你的应用" : "从一个想法开始" }}</h3>
        <p>
          应用是答题的容器：先确定名称、描述与类型，再添加题目和评分规则，就能邀请朋友来挑战。
        </p>
        <ul class="asideList">
          <li>
            <b>得分类</b>
            <span>每道题有分值，最终得到总分。</span>
          </li>
          <li>
            <b>测评类</b>
            <span>选项指向不同结果，得到专属测评结论。</span>
          </li>
          <li>
            <b>AI 评分</b>
            <span>让模型根据题目内容给出灵活评价。</span>
          </li>
        </ul>
      </div>

      <a-form
        class="addForm"
        :model="form"
        layout="vertical"
        @submit="handleSubmit"
      >
        <a-form-item field="appName" label="应用名称">
          <a-input
            v-model="form.appName"
            placeholder="例如：Java 入门自测"
            size="large"
            allow-clear
          />
        </a-form-item>
        <a-form-item field="appDesc" label="应用描述">
          <a-textarea
            v-model="form.appDesc"
            placeholder="用一两句话介绍这个应用考察什么"
            :auto-size="{ minRows: 2, maxRows: 4 }"
            :max-length="200"
            show-word-limit
          />
        </a-form-item>
        <a-form-item field="appIcon" label="应用图标地址">
          <a-input
            v-model="form.appIcon"
            placeholder="https://example.com/icon.png"
            size="large"
            allow-clear
          />
          <div v-if="form.appIcon" class="iconPreview">
            <img :src="form.appIcon" alt="图标预览" />
            <span>图标预览</span>
          </div>
        </a-form-item>
        <div class="formRow">
          <a-form-item field="appType" label="应用类型">
            <a-select
              v-model="form.appType"
              placeholder="请选择应用类型"
              size="large"
            >
              <a-option
                v-for="(value, key) of APP_TYPE_MAP"
                :key="key"
                :value="Number(key)"
                :label="value"
              />
            </a-select>
          </a-form-item>
          <a-form-item field="scoringStrategy" label="评分策略">
            <a-select
              v-model="form.scoringStrategy"
              placeholder="请选择评分策略"
              size="large"
            >
              <a-option
                v-for="(value, key) of APP_SCORING_STRATEGY_MAP"
                :key="key"
                :value="Number(key)"
                :label="value"
              />
            </a-select>
          </a-form-item>
        </div>

        <div class="formActions">
          <a-button type="primary" html-type="submit" size="large">
            {{ id ? "保存修改" : "创建应用" }}
          </a-button>
          <span class="formHint">保存后可继续配置题目与评分。</span>
        </div>
      </a-form>
    </div>
  </div>
</template>

<script setup lang="ts">
import { defineProps, ref, watchEffect, withDefaults } from "vue";
import API from "@/api";
import message from "@arco-design/web-vue/es/message";
import { useRouter } from "vue-router";
import {
  addAppUsingPost,
  editAppUsingPost,
  getAppVoByIdUsingGet,
} from "@/api/appController";
import { APP_SCORING_STRATEGY_MAP, APP_TYPE_MAP } from "@/constant/app";
import PageHeader from "@/components/PageHeader.vue";

interface Props {
  id: string;
}

const props = withDefaults(defineProps<Props>(), {
  id: () => {
    return "";
  },
});

const router = useRouter();

const form = ref({
  appDesc: "",
  appIcon: "",
  appName: "",
  appType: 0,
  scoringStrategy: 0,
} as API.AppAddRequest);

const oldApp = ref<API.AppVO>();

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
  if (res.data.code === 0 && res.data.data) {
    oldApp.value = res.data.data;
    form.value = res.data.data;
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
  let res: any;
  // 如果是修改
  if (props.id) {
    res = await editAppUsingPost({
      id: props.id as any,
      ...form.value,
    });
  } else {
    // 创建
    res = await addAppUsingPost(form.value);
  }
  if (res.data.code === 0) {
    message.success("操作成功，即将跳转到应用详情页");
    setTimeout(() => {
      router.push(`/app/detail/${props.id || res.data.data}`);
    }, 3000);
  } else {
    message.error("操作失败，" + res.data.message);
  }
};
</script>

<style scoped>
.formPage {
  max-width: 1080px;
  margin: 0 auto;
}

.formCard {
  display: grid;
  grid-template-columns: minmax(0, 0.8fr) minmax(0, 1.2fr);
  gap: 12px;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: var(--radius-xl);
  background: rgba(255, 255, 255, 0.92);
  box-shadow: var(--shadow-lg);
  animation: fadeUp 0.35s ease both;
}

.formAside {
  padding: 38px 34px;
  color: #fff;
  background:
    radial-gradient(80% 60% at 100% 0%, rgba(255, 255, 255, 0.16), transparent 60%),
    linear-gradient(155deg, #4a3ada, #6a55f5 55%, #34b7a4 130%);
}

.asideIcon {
  display: grid;
  place-items: center;
  width: 46px;
  height: 46px;
  margin-bottom: 22px;
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.16);
  border: 1px solid rgba(255, 255, 255, 0.24);
  font-size: 22px;
}

.formAside h3 {
  margin: 0 0 10px;
  color: #fff;
  font-size: 21px;
  letter-spacing: -0.02em;
}

.formAside p {
  margin: 0 0 26px;
  color: rgba(255, 255, 255, 0.8);
  font-size: 13px;
  line-height: 1.85;
}

.asideList {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.asideList li {
  padding-top: 14px;
  border-top: 1px solid rgba(255, 255, 255, 0.16);
  color: rgba(255, 255, 255, 0.72);
  font-size: 12.5px;
  line-height: 1.7;
}

.asideList b {
  display: block;
  margin-bottom: 2px;
  color: #fff;
  font-size: 13px;
}

.asideList span {
  display: block;
  color: rgba(255, 255, 255, 0.72);
  font-size: 12.5px;
  line-height: 1.7;
}

.addForm {
  padding: 34px 36px 30px;
}

.formRow {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.iconPreview {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 10px;
  color: var(--ink-4);
  font-size: 12px;
}

.iconPreview img {
  width: 44px;
  height: 44px;
  object-fit: cover;
  border-radius: 12px;
  border: 1px solid var(--line);
}

.formActions {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-top: 6px;
  padding-top: 20px;
  border-top: 1px solid var(--line);
}

.formHint {
  color: var(--ink-4);
  font-size: 12px;
}

@media (max-width: 860px) {
  .formCard {
    grid-template-columns: 1fr;
  }

  .formAside {
    padding: 26px;
  }

  .addForm {
    padding: 24px 22px;
  }

  .formRow {
    grid-template-columns: 1fr;
    gap: 0;
  }
}
</style>

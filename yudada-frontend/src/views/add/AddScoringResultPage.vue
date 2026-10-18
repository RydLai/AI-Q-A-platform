<template>
  <div id="addScoringResultPage" class="dataPage">
    <PageHeader
      eyebrow="应用配置"
      title="设置评分"
      description="为每个分数区间配置结果名称、描述与配图，让答题结果更有仪式感。"
    >
      <a-button @click="router.push(`/app/detail/${appId}`)">返回应用</a-button>
    </PageHeader>

    <div class="scoringLayout">
      <section class="formCard">
        <div class="cardHead">
          <div>
            <h3>{{ updateId ? "修改评分结果" : "新增评分结果" }}</h3>
            <p>应用编号 #{{ appId }}<span v-if="updateId"> · 正在修改 {{ updateId }}</span></p>
          </div>
          <a-button v-if="updateId" size="small" @click="cancelUpdate">
            退出修改
          </a-button>
        </div>

        <a-form :model="form" layout="vertical" @submit="handleSubmit">
          <a-form-item field="resultName" label="结果名称">
            <a-input
              v-model="form.resultName"
              placeholder="例如：Java 小能手"
              size="large"
            />
          </a-form-item>
          <a-form-item field="resultDesc" label="结果描述">
            <a-textarea
              v-model="form.resultDesc"
              placeholder="描述这个结果代表的水平或性格"
              :auto-size="{ minRows: 2, maxRows: 4 }"
            />
          </a-form-item>
          <a-form-item field="resultPicture" label="结果图标">
            <a-input
              v-model="form.resultPicture"
              placeholder="请输入结果图标地址"
              size="large"
            />
          </a-form-item>
          <div class="formRow">
            <a-form-item field="resultProp" label="结果集">
              <a-input-tag
                v-model="form.resultProp"
                placeholder="输入后回车确认"
                allow-clear
              />
            </a-form-item>
            <a-form-item field="resultScoreRange" label="结果得分范围">
              <a-input-number
                v-model="form.resultScoreRange"
                placeholder="例如：80"
                size="large"
                style="width: 100%"
              />
            </a-form-item>
          </div>
          <a-button
            type="primary"
            html-type="submit"
            size="large"
            long
            class="submitBtn"
          >
            {{ updateId ? "保存修改" : "添加评分结果" }}
          </a-button>
        </a-form>
      </section>

      <section class="tableCard">
        <h3 class="tableTitle">已配置的评分结果</h3>
        <ScoringResultTable :appId="appId" :doUpdate="doUpdate" ref="tableRef" />
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { defineProps, ref, withDefaults } from "vue";
import API from "@/api";
import { useRouter } from "vue-router";
import ScoringResultTable from "@/views/add/components/ScoringResultTable.vue";
import {
  addScoringResultUsingPost,
  editScoringResultUsingPost,
} from "@/api/scoringResultController";
import message from "@arco-design/web-vue/es/message";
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
const tableRef = ref();

// 表单参数
const form = ref({
  resultDesc: "",
  resultName: "",
  resultPicture: "",
} as API.ScoringResultAddRequest);

const updateId = ref<any>();

const doUpdate = (scoringResult: API.ScoringResultVO) => {
  updateId.value = scoringResult.id;
  form.value = scoringResult;
};

const cancelUpdate = () => {
  updateId.value = undefined;
  form.value = {
    resultDesc: "",
    resultName: "",
    resultPicture: "",
  } as API.ScoringResultAddRequest;
};

/**
 * 提交
 */
const handleSubmit = async () => {
  if (!props.appId) {
    return;
  }
  let res: any;
  // 如果是修改
  if (updateId.value) {
    res = await editScoringResultUsingPost({
      id: updateId.value as any,
      ...form.value,
    });
  } else {
    // 创建
    res = await addScoringResultUsingPost({
      appId: props.appId as any,
      ...form.value,
    });
  }
  if (res.data.code === 0) {
    message.success("操作成功");
  } else {
    message.error("操作失败，" + res.data.message);
  }
  if (tableRef.value) {
    tableRef.value.loadData();
    updateId.value = undefined;
  }
};
</script>

<style scoped>
.scoringLayout {
  display: grid;
  grid-template-columns: minmax(300px, 380px) minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}

.formCard {
  padding: 26px;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  background: rgba(255, 255, 255, 0.92);
  box-shadow: var(--shadow-md);
  animation: fadeUp 0.35s ease both;
}

.cardHead {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 20px;
  padding-bottom: 16px;
  border-bottom: 1px solid var(--line);
}

.cardHead h3 {
  margin: 0;
  font-size: 17px;
}

.cardHead p {
  margin: 4px 0 0;
  color: var(--ink-4);
  font-size: 11.5px;
}

.formRow {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.submitBtn {
  margin-top: 4px;
}

.tableCard {
  padding: 22px;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  background: rgba(255, 255, 255, 0.92);
  box-shadow: var(--shadow-sm);
}

.tableTitle {
  margin: 0 0 16px;
  font-size: 17px;
}

@media (max-width: 1000px) {
  .scoringLayout {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 560px) {
  .formRow {
    grid-template-columns: 1fr;
    gap: 0;
  }
}
</style>

<template>
  <div class="adminPage">
    <PageHeader
      eyebrow="管理后台"
      title="题目管理"
      description="查看各应用下的题目内容，清理异常或重复的题目数据。"
    />

    <section class="filterCard">
      <a-form
        :model="formSearchParams"
        layout="inline"
        class="filterForm"
        @submit="doSearch"
      >
        <a-form-item field="appId" label="应用 id">
          <a-input
            v-model="formSearchParams.appId"
            placeholder="请输入应用 id"
            allow-clear
          />
        </a-form-item>
        <a-form-item field="userId" label="用户 id">
          <a-input
            v-model="formSearchParams.userId"
            placeholder="请输入用户 id"
            allow-clear
          />
        </a-form-item>
        <a-form-item>
          <a-button type="primary" html-type="submit">
            <template #icon><icon-search /></template>
            搜索
          </a-button>
        </a-form-item>
      </a-form>
    </section>

    <section class="tableCard">
      <a-table
        :columns="tableColumns"
        :data="dataList"
        :scroll="isNarrow ? undefined : { x: 1200 }"
        :pagination="{
          showTotal: true,
          pageSize: searchParams.pageSize,
          current: searchParams.current,
          total,
        }"
        @page-change="onPageChange"
      >
        <template #questionContent="{ record }">
          <div class="questionCell">
            <span
              v-for="(title, index) in questionTitles(record)"
              :key="index"
              class="questionLine"
            >
              <i>{{ String(index + 1).padStart(2, "0") }}</i>
              {{ title }}
            </span>
            <span v-if="!questionTitles(record).length" class="muted">
              暂无题目内容
            </span>
          </div>
        </template>
        <template #createTime="{ record }">
          {{ dayjs(record.createTime).format("YYYY-MM-DD HH:mm") }}
        </template>
        <template #updateTime="{ record }">
          {{ dayjs(record.updateTime).format("YYYY-MM-DD HH:mm") }}
        </template>
        <template #optional="{ record }">
          <a-space>
            <a-button size="small" status="danger" @click="doDelete(record)">
              删除
            </a-button>
          </a-space>
        </template>
      </a-table>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watchEffect } from "vue";
import {
  deleteQuestionUsingPost,
  listQuestionByPageUsingPost,
} from "@/api/questionController";
import API from "@/api";
import message from "@arco-design/web-vue/es/message";
import { dayjs } from "@arco-design/web-vue/es/_utils/date";
import PageHeader from "@/components/PageHeader.vue";
import { IconSearch } from "@arco-design/web-vue/es/icon";
import { useMediaQuery } from "@/hooks/useMediaQuery";

const formSearchParams = ref<API.QuestionQueryRequest>({});

// 初始化搜索条件（不应该被修改）
const initSearchParams = {
  current: 1,
  pageSize: 10,
};

const searchParams = ref<API.QuestionQueryRequest>({
  ...initSearchParams,
});
const dataList = ref<API.Question[]>([]);
const total = ref<number>(0);

/**
 * 安全地解析题目内容，避免非法 JSON 导致表格渲染失败
 */
const questionTitles = (record: API.Question): string[] => {
  try {
    const list = JSON.parse(record.questionContent || "[]");
    return Array.isArray(list)
      ? list
          .map((question: any) => question?.title)
          .filter((title: unknown): title is string => !!title)
      : [];
  } catch {
    return [];
  }
};

/**
 * 加载数据
 */
const loadData = async () => {
  const res = await listQuestionByPageUsingPost(searchParams.value);
  if (res.data.code === 0) {
    dataList.value = res.data.data?.records || [];
    total.value = res.data.data?.total || 0;
  } else {
    message.error("获取数据失败，" + res.data.message);
  }
};

/**
 * 执行搜索
 */
const doSearch = () => {
  searchParams.value = {
    ...initSearchParams,
    ...formSearchParams.value,
  };
};

/**
 * 当分页变化时，改变搜索条件，触发数据加载
 * @param page
 */
const onPageChange = (page: number) => {
  searchParams.value = {
    ...searchParams.value,
    current: page,
  };
};

/**
 * 删除
 * @param record
 */
const doDelete = async (record: API.Question) => {
  if (!record.id) {
    return;
  }

  const res = await deleteQuestionUsingPost({
    id: record.id,
  });
  if (res.data.code === 0) {
    loadData();
  } else {
    message.error("删除失败，" + res.data.message);
  }
};

/**
 * 监听 searchParams 变量，改变时触发数据的重新加载
 */
watchEffect(() => {
  loadData();
});

// 表格列配置
const columns = [
  { title: "id", dataIndex: "id", width: 80 },
  {
    title: "题目内容",
    dataIndex: "questionContent",
    slotName: "questionContent",
    width: 460,
  },
  { title: "应用 id", dataIndex: "appId", width: 110 },
  { title: "用户 id", dataIndex: "userId", width: 110 },
  {
    title: "创建时间",
    dataIndex: "createTime",
    slotName: "createTime",
    width: 150,
  },
  {
    title: "更新时间",
    dataIndex: "updateTime",
    slotName: "updateTime",
    width: 150,
  },
  {
    title: "操作",
    slotName: "optional",
    width: 100,
    fixed: "right" as const,
  },
];

const isNarrow = useMediaQuery();
const MOBILE_KEYS = ["questionContent", "optional"];
const tableColumns = computed(() =>
  isNarrow.value
    ? (columns as any[])
        .filter((column) =>
          MOBILE_KEYS.includes(column.dataIndex ?? column.slotName ?? "")
        )
        .map((column) => ({
          ...column,
          fixed: undefined,
          width: undefined,
        }))
    : columns
);
</script>

<style scoped>
.questionCell {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 4px 0;
}

.questionLine {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--ink-2);
  font-size: 12.5px;
}

.questionLine i {
  margin-right: 6px;
  color: var(--brand-400);
  font-style: normal;
  font-weight: 600;
}
</style>

<template>
  <div class="adminPage">
    <PageHeader
      eyebrow="管理后台"
      title="回答管理"
      description="审阅用户提交的答题记录与评分结果，处理异常数据。"
    />

    <section class="filterCard">
      <a-form
        :model="formSearchParams"
        layout="inline"
        class="filterForm"
        @submit="doSearch"
      >
        <a-form-item field="resultName" label="结果名称">
          <a-input
            v-model="formSearchParams.resultName"
            placeholder="请输入结果名称"
            allow-clear
          />
        </a-form-item>
        <a-form-item field="resultDesc" label="结果描述">
          <a-input
            v-model="formSearchParams.resultDesc"
            placeholder="请输入结果描述"
            allow-clear
          />
        </a-form-item>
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
        :scroll="isNarrow ? undefined : { x: 1500 }"
        :pagination="{
          showTotal: true,
          pageSize: searchParams.pageSize,
          current: searchParams.current,
          total,
        }"
        @page-change="onPageChange"
      >
        <template #resultPicture="{ record }">
          <a-avatar :size="40" :image-url="record.resultPicture" shape="square">
            {{ (record.resultName ?? "?").charAt(0) }}
          </a-avatar>
        </template>
        <template #appType="{ record }">
          <a-tag color="arcoblue">{{ APP_TYPE_MAP[record.appType] }}</a-tag>
        </template>
        <template #scoringStrategy="{ record }">
          <a-tag color="green">{{ APP_SCORING_STRATEGY_MAP[record.scoringStrategy] }}</a-tag>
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
  deleteUserAnswerUsingPost,
  listUserAnswerByPageUsingPost,
} from "@/api/userAnswerController";
import API from "@/api";
import message from "@arco-design/web-vue/es/message";
import { dayjs } from "@arco-design/web-vue/es/_utils/date";
import { APP_SCORING_STRATEGY_MAP, APP_TYPE_MAP } from "@/constant/app";
import PageHeader from "@/components/PageHeader.vue";
import { IconSearch } from "@arco-design/web-vue/es/icon";
import { useMediaQuery } from "@/hooks/useMediaQuery";

const formSearchParams = ref<API.UserAnswerQueryRequest>({});

// 初始化搜索条件（不应该被修改）
const initSearchParams = {
  current: 1,
  pageSize: 10,
};

const searchParams = ref<API.UserAnswerQueryRequest>({
  ...initSearchParams,
});
const dataList = ref<API.UserAnswer[]>([]);
const total = ref<number>(0);

/**
 * 加载数据
 */
const loadData = async () => {
  const res = await listUserAnswerByPageUsingPost(searchParams.value);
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
const doDelete = async (record: API.UserAnswer) => {
  if (!record.id) {
    return;
  }

  const res = await deleteUserAnswerUsingPost({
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
  { title: "选项", dataIndex: "choices", width: 110, ellipsis: true },
  { title: "结果 id", dataIndex: "resultId", width: 110, ellipsis: true },
  { title: "名称", dataIndex: "resultName", width: 140, ellipsis: true },
  {
    title: "描述",
    dataIndex: "resultDesc",
    width: 230,
    ellipsis: true,
    tooltip: true,
  },
  {
    title: "图片",
    dataIndex: "resultPicture",
    slotName: "resultPicture",
    width: 80,
  },
  { title: "得分", dataIndex: "resultScore", width: 80 },
  { title: "应用 id", dataIndex: "appId", width: 100 },
  { title: "应用类型", dataIndex: "appType", slotName: "appType", width: 110 },
  {
    title: "评分策略",
    dataIndex: "scoringStrategy",
    slotName: "scoringStrategy",
    width: 110,
  },
  { title: "用户 id", dataIndex: "userId", width: 100 },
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
const MOBILE_KEYS = ["resultName", "resultScore", "optional"];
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

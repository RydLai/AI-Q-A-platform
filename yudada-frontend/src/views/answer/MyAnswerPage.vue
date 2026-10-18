<template>
  <div class="myAnswerPage">
    <PageHeader
      eyebrow="我的学习"
      title="我的答题"
      description="回看每一次作答的结果与得分，也可以清理不再需要的记录。"
    >
      <a-button @click="$router.push('/')">去发现应用</a-button>
    </PageHeader>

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
        :pagination="{
          showTotal: true,
          pageSize: searchParams.pageSize,
          current: searchParams.current,
          total,
        }"
        @page-change="onPageChange"
      >
        <template #resultPicture="{ record }">
          <a-image
            v-if="record.resultPicture"
            width="56"
            :src="record.resultPicture"
          />
          <span v-else class="muted">—</span>
        </template>
        <template #resultName="{ record }">
          <span class="resultName">{{ record.resultName || "—" }}</span>
        </template>
        <template #resultScore="{ record }">
          <span class="score">{{ record.resultScore ?? "—" }}</span>
        </template>
        <template #createTime="{ record }">
          {{ dayjs(record.createTime).format("YYYY-MM-DD HH:mm") }}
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
  listMyUserAnswerVoByPageUsingPost,
} from "@/api/userAnswerController";
import API from "@/api";
import message from "@arco-design/web-vue/es/message";
import { dayjs } from "@arco-design/web-vue/es/_utils/date";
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
const dataList = ref<API.UserAnswerVO[]>([]);
const total = ref<number>(0);

/**
 * 加载数据
 */
const loadData = async () => {
  const res = await listMyUserAnswerVoByPageUsingPost(searchParams.value);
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
  {
    title: "结果名称",
    dataIndex: "resultName",
    slotName: "resultName",
    width: 170,
  },
  {
    title: "结果描述",
    dataIndex: "resultDesc",
    ellipsis: true,
    tooltip: true,
  },
  {
    title: "图片",
    dataIndex: "resultPicture",
    slotName: "resultPicture",
    width: 80,
  },
  {
    title: "得分",
    dataIndex: "resultScore",
    slotName: "resultScore",
    width: 80,
  },
  {
    title: "应用 id",
    dataIndex: "appId",
    width: 110,
  },
  {
    title: "作答时间",
    dataIndex: "createTime",
    slotName: "createTime",
    width: 160,
  },
  {
    title: "操作",
    slotName: "optional",
    width: 100,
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
        .map((column) => ({ ...column, width: undefined }))
    : columns
);
</script>

<style scoped>
.myAnswerPage {
  animation: fadeUp 0.35s ease both;
}

.filterCard {
  margin-bottom: 16px;
  padding: 18px 20px 2px;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  background: rgba(255, 255, 255, 0.82);
  box-shadow: var(--shadow-sm);
}

.filterForm :deep(.arco-form-item) {
  margin-bottom: 16px;
}

.tableCard {
  padding: 16px;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  background: rgba(255, 255, 255, 0.92);
  box-shadow: var(--shadow-sm);
}

.tableCard :deep(.arco-table-border) {
  border: none;
}

.resultName {
  font-weight: 600;
  color: var(--ink-1);
}

.score {
  font-weight: 700;
  color: var(--brand-700);
}
</style>

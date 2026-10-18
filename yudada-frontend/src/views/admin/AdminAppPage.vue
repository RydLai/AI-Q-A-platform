<template>
  <div class="adminPage">
    <PageHeader
      eyebrow="管理后台"
      title="应用管理"
      description="审核用户提交的答题应用，控制上架状态并清理不合规内容。"
    />

    <section class="filterCard">
      <a-form
        :model="formSearchParams"
        layout="inline"
        class="filterForm"
        @submit="doSearch"
      >
        <a-form-item field="appName" label="应用名称">
          <a-input
            v-model="formSearchParams.appName"
            placeholder="请输入应用名称"
            allow-clear
          />
        </a-form-item>
        <a-form-item field="appDesc" label="应用描述">
          <a-input
            v-model="formSearchParams.appDesc"
            placeholder="请输入应用描述"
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
        :scroll="isNarrow ? undefined : { x: 1900 }"
        :pagination="{
          showTotal: true,
          pageSize: searchParams.pageSize,
          current: searchParams.current,
          total,
        }"
        @page-change="onPageChange"
      >
        <template #appName="{ record }">
          <div class="nameCell">
            <span class="appNameText">{{ record.appName || "—" }}</span>
            <a-tag
              v-if="isNarrow"
              :color="
                record.reviewStatus === REVIEW_STATUS_ENUM.PASS
                  ? 'green'
                  : record.reviewStatus === REVIEW_STATUS_ENUM.REJECT
                  ? 'red'
                  : 'orange'
              "
            >
              {{ REVIEW_STATUS_MAP[record.reviewStatus] }}
            </a-tag>
          </div>
        </template>
        <template #appIcon="{ record }">
          <a-avatar :size="40" :image-url="record.appIcon" shape="square">
            {{ (record.appName ?? '?').charAt(0) }}
          </a-avatar>
        </template>
        <template #appType="{ record }">
          <a-tag color="arcoblue">{{ APP_TYPE_MAP[record.appType] }}</a-tag>
        </template>
        <template #scoringStrategy="{ record }">
          <a-tag color="green">{{ APP_SCORING_STRATEGY_MAP[record.scoringStrategy] }}</a-tag>
        </template>
        <template #reviewStatus="{ record }">
          <a-tag
            :color="
              record.reviewStatus === REVIEW_STATUS_ENUM.PASS
                ? 'green'
                : record.reviewStatus === REVIEW_STATUS_ENUM.REJECT
                ? 'red'
                : 'orange'
            "
          >
            {{ REVIEW_STATUS_MAP[record.reviewStatus] }}
          </a-tag>
        </template>
        <template #reviewTime="{ record }">
          {{
            record.reviewTime &&
            dayjs(record.reviewTime).format("YYYY-MM-DD HH:mm")
          }}
        </template>
        <template #createTime="{ record }">
          {{ dayjs(record.createTime).format("YYYY-MM-DD HH:mm") }}
        </template>
        <template #updateTime="{ record }">
          {{ dayjs(record.updateTime).format("YYYY-MM-DD HH:mm") }}
        </template>
        <template #optional="{ record }">
          <a-space>
            <a-button
              v-if="record.reviewStatus !== REVIEW_STATUS_ENUM.PASS"
              size="small"
              status="success"
              @click="doReview(record, REVIEW_STATUS_ENUM.PASS, '')"
            >
              通过
            </a-button>
            <a-button
              v-if="record.reviewStatus !== REVIEW_STATUS_ENUM.REJECT"
              size="small"
              status="warning"
              @click="doReview(record, REVIEW_STATUS_ENUM.REJECT, '不符合上架要求')"
            >
              拒绝
            </a-button>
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
  deleteAppUsingPost,
  listAppByPageUsingPost,
} from "@/api/appController";
import API from "@/api";
import message from "@arco-design/web-vue/es/message";
import { dayjs } from "@arco-design/web-vue/es/_utils/date";
import {
  APP_SCORING_STRATEGY_MAP,
  APP_TYPE_MAP,
  REVIEW_STATUS_ENUM,
  REVIEW_STATUS_MAP,
} from "@/constant/app";
import { doAppReviewUsingPost } from "@/api/appController";
import PageHeader from "@/components/PageHeader.vue";
import { IconSearch } from "@arco-design/web-vue/es/icon";
import { useMediaQuery } from "@/hooks/useMediaQuery";

const formSearchParams = ref<API.AppQueryRequest>({});

// 初始化搜索条件（不应该被修改）
const initSearchParams = {
  current: 1,
  pageSize: 10,
};

const searchParams = ref<API.AppQueryRequest>({
  ...initSearchParams,
});
const dataList = ref<API.App[]>([]);
const total = ref<number>(0);

/**
 * 加载数据
 */
const loadData = async () => {
  const res = await listAppByPageUsingPost(searchParams.value);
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
const doDelete = async (record: API.App) => {
  if (!record.id) {
    return;
  }

  const res = await deleteAppUsingPost({
    id: record.id,
  });
  if (res.data.code === 0) {
    loadData();
  } else {
    message.error("删除失败，" + res.data.message);
  }
};

/**
 * 审核
 * @param record
 * @param reviewStatus
 * @param reviewMessage
 */
const doReview = async (
  record: API.App,
  reviewStatus: number,
  reviewMessage?: string
) => {
  if (!record.id) {
    return;
  }

  const res = await doAppReviewUsingPost({
    id: record.id,
    reviewStatus,
    reviewMessage,
  });
  if (res.data.code === 0) {
    loadData();
  } else {
    message.error("审核失败，" + res.data.message);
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
    title: "id",
    dataIndex: "id",
    width: 80,
  },
  {
    title: "名称",
    dataIndex: "appName",
    slotName: "appName",
    width: 160,
  },
  {
    title: "描述",
    dataIndex: "appDesc",
    width: 240,
    ellipsis: true,
    tooltip: true,
  },
  {
    title: "图标",
    dataIndex: "appIcon",
    slotName: "appIcon",
    width: 80,
  },
  {
    title: "应用类型",
    dataIndex: "appType",
    slotName: "appType",
    width: 110,
  },
  {
    title: "评分策略",
    dataIndex: "scoringStrategy",
    slotName: "scoringStrategy",
    width: 110,
  },
  {
    title: "审核状态",
    dataIndex: "reviewStatus",
    slotName: "reviewStatus",
    width: 120,
  },
  {
    title: "审核信息",
    dataIndex: "reviewMessage",
    width: 170,
    ellipsis: true,
    tooltip: true,
  },
  {
    title: "审核时间",
    dataIndex: "reviewTime",
    slotName: "reviewTime",
    width: 150,
  },
  {
    title: "审核人 id",
    dataIndex: "reviewerId",
    width: 110,
  },
  {
    title: "用户 id",
    dataIndex: "userId",
    width: 100,
  },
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
    width: 200,
    fixed: "right" as const,
  },
];

const isNarrow = useMediaQuery();
const MOBILE_KEYS = ["appName", "optional"];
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
.nameCell {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  min-width: 0;
}

.appNameText {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.nameCell :deep(.arco-tag) {
  flex-shrink: 0;
}
</style>

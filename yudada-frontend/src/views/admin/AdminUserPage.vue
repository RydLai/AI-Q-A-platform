<template>
  <div class="adminPage">
    <PageHeader
      eyebrow="管理后台"
      title="用户管理"
      description="查看平台注册用户，处理违规账号与异常数据。"
    />

    <section class="filterCard">
      <a-form
        :model="formSearchParams"
        layout="inline"
        class="filterForm"
        @submit="doSearch"
      >
        <a-form-item field="userName" label="用户名">
          <a-input
            allow-clear
            v-model="formSearchParams.userName"
            placeholder="请输入用户名"
          />
        </a-form-item>
        <a-form-item field="userProfile" label="用户简介">
          <a-input
            allow-clear
            v-model="formSearchParams.userProfile"
            placeholder="请输入用户简介"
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
        :scroll="isNarrow ? undefined : { x: 1300 }"
        :pagination="{
          showTotal: true,
          pageSize: searchParams.pageSize,
          current: searchParams.current,
          total,
        }"
        @page-change="onPageChange"
      >
        <template #userAvatar="{ record }">
          <a-avatar :size="40" :image-url="record.userAvatar" shape="square">
            {{ (record.userName ?? record.userAccount ?? "?").charAt(0) }}
          </a-avatar>
        </template>
        <template #userRole="{ record }">
          <a-tag :color="record.userRole === 'admin' ? 'arcoblue' : 'gray'">
            {{ record.userRole === "admin" ? "管理员" : "普通用户" }}
          </a-tag>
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
  deleteUserUsingPost,
  listUserByPageUsingPost,
} from "@/api/userController";
import API from "@/api";
import message from "@arco-design/web-vue/es/message";
import { dayjs } from "@arco-design/web-vue/es/_utils/date";
import PageHeader from "@/components/PageHeader.vue";
import { IconSearch } from "@arco-design/web-vue/es/icon";
import { useMediaQuery } from "@/hooks/useMediaQuery";

const formSearchParams = ref<API.UserQueryRequest>({});

// 初始化搜索条件（不应该被修改）
const initSearchParams = {
  current: 1,
  pageSize: 10,
};

const searchParams = ref<API.UserQueryRequest>({
  ...initSearchParams,
});
const dataList = ref<API.User[]>([]);
const total = ref<number>(0);

/**
 * 加载数据
 */
const loadData = async () => {
  const res = await listUserByPageUsingPost(searchParams.value);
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
const doDelete = async (record: API.User) => {
  if (!record.id) {
    return;
  }

  const res = await deleteUserUsingPost({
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
  { title: "账号", dataIndex: "userAccount", width: 150, ellipsis: true },
  { title: "用户名", dataIndex: "userName", width: 150, ellipsis: true },
  {
    title: "用户头像",
    dataIndex: "userAvatar",
    slotName: "userAvatar",
    width: 90,
  },
  {
    title: "用户简介",
    dataIndex: "userProfile",
    width: 240,
    ellipsis: true,
    tooltip: true,
  },
  { title: "权限", dataIndex: "userRole", slotName: "userRole", width: 110 },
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
const MOBILE_KEYS = ["userName", "userRole", "optional"];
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

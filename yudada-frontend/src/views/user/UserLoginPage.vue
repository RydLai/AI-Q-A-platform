<template>
  <div id="userLoginPage" class="authFormPage">
    <span class="eyebrow">Welcome back</span>
    <h2>登录账号</h2>
    <p class="sub">继续你的答题挑战与创作。</p>

    <a-form
      :model="form"
      layout="vertical"
      class="authForm"
      @submit="handleSubmit"
    >
      <a-form-item field="userAccount" label="账号" :rules="[{ required: true, message: '请输入账号' }]">
        <a-input
          v-model="form.userAccount"
          placeholder="请输入账号"
          size="large"
          allow-clear
          autocomplete="username"
        >
          <template #prefix><icon-user /></template>
        </a-input>
      </a-form-item>

      <a-form-item
        field="userPassword"
        tooltip="密码不小于 8 位"
        label="密码"
        :rules="[{ required: true, message: '请输入密码' }]"
      >
        <a-input-password
          v-model="form.userPassword"
          placeholder="请输入密码"
          size="large"
          autocomplete="current-password"
        >
          <template #prefix><icon-lock /></template>
        </a-input-password>
      </a-form-item>

      <a-button
        type="primary"
        html-type="submit"
        long
        size="large"
        class="submitBtn"
        :loading="submitting"
      >
        登录
      </a-button>
    </a-form>

    <div class="switch">
      <span>还没有账号？</span>
      <router-link to="/user/register">立即注册</router-link>
    </div>
  </div>
</template>

<script setup lang="ts">
import { safeRedirect } from "@/utils/safeRedirect";
import { reactive, ref } from "vue";
import API from "@/api";
import { userLoginUsingPost } from "@/api/userController";
import { useLoginUserStore } from "@/store/userStore";
import message from "@arco-design/web-vue/es/message";
import { useRoute, useRouter } from "vue-router";
import { IconLock, IconUser } from "@arco-design/web-vue/es/icon";

const loginUserStore = useLoginUserStore();
const router = useRouter();
const route = useRoute();
const submitting = ref(false);

const form = reactive({
  userAccount: "",
  userPassword: "",
} as API.UserLoginRequest);

/**
 * 提交
 */
const handleSubmit = async () => {
  if (submitting.value) return;
  submitting.value = true;
  try {
    const res = await userLoginUsingPost(form);
    if (res.data.code === 0) {
      await loginUserStore.fetchLoginUser();
      message.success("登录成功");
      router.push({
        path: safeRedirect(route.query.redirect),
        replace: true,
      });
    } else {
      message.error("登录失败，" + res.data.message);
    }
  } catch {
    message.error("登录失败，请检查网络连接");
  } finally {
    submitting.value = false;
  }
};
</script>

<style scoped>
.authFormPage {
  text-align: left;
}

.authFormPage h2 {
  margin: 8px 0 6px;
  font-size: 28px;
  letter-spacing: -0.03em;
}

.sub {
  margin: 0 0 26px;
  color: var(--ink-3);
  font-size: 13.5px;
}

.authForm :deep(.arco-form-item) {
  margin-bottom: 20px;
}

.authForm :deep(.arco-form-item-label) {
  color: var(--ink-2);
  font-size: 12.5px;
  font-weight: 600;
}

.authForm :deep(.arco-input-wrapper) {
  height: 46px;
  border-radius: 12px;
  background: #fbfbfe;
}

.authForm :deep(.arco-input-prefix) {
  color: var(--ink-4);
  padding-right: 8px;
}

.submitBtn {
  height: 46px;
  margin-top: 6px;
  border-radius: 12px;
  font-size: 15px;
}

.switch {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  margin-top: 22px;
  padding-top: 20px;
  border-top: 1px solid var(--line);
  color: var(--ink-3);
  font-size: 13px;
}

.switch a {
  color: var(--brand-600);
  font-weight: 600;
  text-decoration: none;
}
</style>

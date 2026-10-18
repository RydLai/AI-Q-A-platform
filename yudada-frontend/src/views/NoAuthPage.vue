<template>
  <div id="noAuthPage" class="noAuthPage">
    <div class="noAuthCard">
      <div class="art">
        <span class="lock">🔒</span>
        <span class="code">403</span>
      </div>
      <span class="eyebrow">访问受限</span>
      <h1>这里需要更高的权限</h1>
      <p>
        你当前的账号没有访问这个页面的权限。可以返回首页继续浏览，或切换到管理员账号后再试。
      </p>
      <div class="actions">
        <a-button type="primary" size="large" @click="$router.push('/')">
          返回首页
        </a-button>
        <a-button size="large" @click="$router.push('/user/login')">
          重新登录
        </a-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts"></script>

<style scoped>
.noAuthPage {
  display: grid;
  place-items: center;
  min-height: 60vh;
  padding: 40px 20px;
}

.noAuthCard {
  width: min(520px, 100%);
  padding: 44px 40px;
  border: 1px solid var(--line);
  border-radius: var(--radius-xl);
  background: rgba(255, 255, 255, 0.9);
  box-shadow: var(--shadow-lg);
  text-align: center;
  animation: fadeUp 0.4s ease both;
}

.art {
  position: relative;
  width: 110px;
  height: 110px;
  margin: 0 auto 22px;
  border-radius: 32px;
  background: linear-gradient(140deg, var(--brand-100), #eafaf6);
  display: grid;
  place-items: center;
}

.lock {
  font-size: 42px;
  filter: drop-shadow(0 8px 14px rgba(90, 72, 240, 0.25));
}

.code {
  position: absolute;
  right: -10px;
  bottom: -6px;
  padding: 2px 9px;
  border-radius: 8px;
  background: #fff;
  border: 1px solid var(--line);
  color: var(--brand-600);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.16em;
}

.noAuthCard h1 {
  margin: 10px 0 12px;
  font-size: 26px;
  letter-spacing: -0.03em;
}

.noAuthCard p {
  margin: 0 auto 26px;
  max-width: 380px;
  color: var(--ink-3);
  font-size: 14px;
  line-height: 1.8;
}

.actions {
  display: flex;
  justify-content: center;
  gap: 10px;
  flex-wrap: wrap;
}
</style>

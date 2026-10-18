<template>
  <div id="userLayout">
    <aside class="aside">
      <span class="aura auraA" aria-hidden="true" />
      <span class="aura auraB" aria-hidden="true" />

      <router-link to="/" class="brand">
        <span class="brandMark">
          <img src="../assets/logo.png" class="logo" :alt="SITE_NAME" />
        </span>
        <strong>{{ SITE_NAME }}</strong>
      </router-link>

      <div class="asideBody">
        <span class="eyebrow">Smart quiz, real growth</span>
        <h1>让学习，<br />有一次漂亮的反馈</h1>
        <p class="lead">
          从文档到题目，从作答到评分。AI 帮你把读过的内容，练成真正的直觉。
        </p>

        <ul class="perks">
          <li>
            <span class="perkIcon"><icon-robot /></span>
            <div>
              <b>AI 智能出题</b>
              <p>上传资料，自动生成有出处的题目。</p>
            </div>
          </li>
          <li>
            <span class="perkIcon"><icon-thunderbolt /></span>
            <div>
              <b>即时评分反馈</b>
              <p>提交即得结果、得分与专属解读。</p>
            </div>
          </li>
          <li>
            <span class="perkIcon"><icon-fire /></span>
            <div>
              <b>热点三关挑战</b>
              <p>把今天的新鲜事，变成明天的常识。</p>
            </div>
          </li>
        </ul>
      </div>

      <p class="asideFoot">© {{ year }} {{ SITE_NAME }} · Code by Ryd</p>
    </aside>

    <main class="main">
      <div class="mainTop">
        <router-link to="/" class="backHome">← 返回首页</router-link>
        <span class="mainHint">开始你的知识练习</span>
      </div>

      <div class="authCard">
        <router-view />
      </div>

      <p class="mainFoot">
        登录即表示你同意合理使用本平台，并尊重他人的创作内容。
      </p>
    </main>
  </div>
</template>

<script setup lang="ts">
import { SITE_NAME } from "@/constant/site";
import {
  IconFire,
  IconRobot,
  IconThunderbolt,
} from "@arco-design/web-vue/es/icon";

const year = new Date().getFullYear();
</script>

<style scoped>
#userLayout {
  display: grid;
  grid-template-columns: minmax(0, 1.02fr) minmax(0, 0.98fr);
  min-height: 100vh;
  background: #fbfbfe;
}

/* ---------- 左侧品牌区 ---------- */
.aside {
  position: relative;
  display: flex;
  flex-direction: column;
  padding: 40px 52px;
  overflow: hidden;
  color: #fff;
  background:
    radial-gradient(90% 70% at 10% 0%, rgba(255, 255, 255, 0.16), transparent 60%),
    linear-gradient(150deg, #3f31c4 0%, #5a48f0 42%, #7a5cff 68%, #2aa79a 130%);
}

.aside::after {
  content: "";
  position: absolute;
  inset: 0;
  background-image: radial-gradient(rgba(255, 255, 255, 0.22) 1px, transparent 1px);
  background-size: 22px 22px;
  mask-image: radial-gradient(ellipse at 70% 60%, #000 10%, transparent 62%);
  -webkit-mask-image: radial-gradient(ellipse at 70% 60%, #000 10%, transparent 62%);
  pointer-events: none;
}

.aura {
  position: absolute;
  border-radius: 50%;
  filter: blur(6px);
  pointer-events: none;
}

.auraA {
  width: 420px;
  height: 420px;
  right: -160px;
  top: -120px;
  background: radial-gradient(circle, rgba(255, 183, 132, 0.38), transparent 65%);
}

.auraB {
  width: 360px;
  height: 360px;
  left: -130px;
  bottom: -140px;
  background: radial-gradient(circle, rgba(79, 209, 189, 0.4), transparent 65%);
}

.brand {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  gap: 12px;
  color: #fff;
  text-decoration: none;
}

.brandMark {
  display: grid;
  place-items: center;
  width: 44px;
  height: 44px;
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.16);
  border: 1px solid rgba(255, 255, 255, 0.28);
  backdrop-filter: blur(10px);
}

.brandMark .logo {
  width: 30px;
  height: 30px;
  object-fit: contain;
}

.brand strong {
  font-size: 16px;
  font-weight: 700;
  letter-spacing: 0.01em;
}

.asideBody {
  position: relative;
  z-index: 1;
  max-width: 460px;
  margin: auto 0;
  padding: 46px 0;
}

.asideBody .eyebrow {
  color: rgba(255, 255, 255, 0.72);
}

.asideBody h1 {
  margin: 18px 0 18px;
  color: #fff;
  font-size: clamp(34px, 4vw, 46px);
  line-height: 1.22;
  letter-spacing: -0.035em;
}

.lead {
  margin: 0 0 34px;
  color: rgba(255, 255, 255, 0.82);
  font-size: 15px;
  line-height: 1.9;
}

.perks {
  display: flex;
  flex-direction: column;
  gap: 18px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.perks li {
  display: flex;
  align-items: flex-start;
  gap: 14px;
}

.perkIcon {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  flex-shrink: 0;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.14);
  border: 1px solid rgba(255, 255, 255, 0.2);
  font-size: 18px;
  backdrop-filter: blur(8px);
}

.perks b {
  display: block;
  font-size: 14px;
  font-weight: 600;
}

.perks p {
  margin: 2px 0 0;
  color: rgba(255, 255, 255, 0.7);
  font-size: 12.5px;
  line-height: 1.7;
}

.asideFoot {
  position: relative;
  z-index: 1;
  margin: 0;
  color: rgba(255, 255, 255, 0.55);
  font-size: 12px;
}

/* ---------- 右侧表单区 ---------- */
.main {
  position: relative;
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 40px 32px;
  background:
    radial-gradient(60% 50% at 90% 0%, rgba(139, 125, 255, 0.12), transparent 70%),
    radial-gradient(50% 40% at 0% 100%, rgba(79, 209, 189, 0.1), transparent 70%);
}

.mainTop {
  position: absolute;
  top: 34px;
  right: 40px;
  left: 40px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.backHome {
  color: var(--ink-3);
  font-size: 13px;
  text-decoration: none;
}

.backHome:hover {
  color: var(--brand-600);
}

.mainHint {
  color: var(--ink-4);
  font-size: 12px;
  letter-spacing: 0.08em;
}

.authCard {
  width: min(420px, 100%);
  margin: 0 auto;
  padding: 34px 34px 30px;
  border: 1px solid rgba(235, 234, 243, 0.9);
  border-radius: 24px;
  background: rgba(255, 255, 255, 0.92);
  box-shadow: 0 30px 70px -40px rgba(40, 30, 100, 0.4), var(--shadow-sm);
  backdrop-filter: blur(12px);
  animation: fadeUp 0.45s cubic-bezier(0.2, 0.8, 0.2, 1) both;
}

.mainFoot {
  margin: 26px auto 0;
  max-width: 380px;
  color: var(--ink-4);
  font-size: 11.5px;
  line-height: 1.7;
  text-align: center;
}

@media (max-width: 960px) {
  #userLayout {
    grid-template-columns: 1fr;
  }

  .aside {
    display: none;
  }

  .main {
    min-height: 100vh;
    padding: 100px 20px 40px;
  }

  .authCard {
    padding: 28px 22px 24px;
  }

  .mainTop {
    top: 26px;
    right: 20px;
    left: 20px;
  }
}
</style>

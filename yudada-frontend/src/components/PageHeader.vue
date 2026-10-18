<template>
  <header class="pageHeader">
    <div class="pageHeaderMain">
      <span v-if="eyebrow" class="eyebrow">{{ eyebrow }}</span>
      <h1>{{ title }}</h1>
      <p v-if="description">{{ description }}</p>
    </div>
    <div v-if="$slots.default" class="pageHeaderActions">
      <slot />
    </div>
  </header>
</template>

<script setup lang="ts">
withDefaults(
  defineProps<{
    title: string;
    description?: string;
    eyebrow?: string;
  }>(),
  {
    description: "",
    eyebrow: "",
  }
);
</script>

<style scoped>
.pageHeader {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 24px;
  flex-wrap: wrap;
  margin-bottom: 24px;
}

.pageHeaderMain h1 {
  margin: 6px 0 0;
  font-size: 30px;
  line-height: 1.25;
}

.pageHeaderMain p {
  margin: 8px 0 0;
  max-width: 620px;
  color: var(--ink-3);
  line-height: 1.75;
}

.pageHeaderActions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

@media (max-width: 640px) {
  .pageHeaderMain h1 {
    font-size: 24px;
  }
}
</style>

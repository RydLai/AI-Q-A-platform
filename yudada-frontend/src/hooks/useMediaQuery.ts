import { onBeforeUnmount, onMounted, ref } from "vue";

/**
 * 简单的媒体查询 hook：用于在小屏上精简表格列等结构。
 * 返回值在挂载后会跟随视口变化。
 */
export function useMediaQuery(query = "(max-width: 760px)") {
  const supported =
    typeof window !== "undefined" && typeof window.matchMedia === "function";
  const matches = ref(supported ? window.matchMedia(query).matches : false);
  let mql: MediaQueryList | undefined;

  const update = (event: MediaQueryListEvent) => {
    matches.value = event.matches;
  };

  onMounted(() => {
    if (!supported) return;
    mql = window.matchMedia(query);
    matches.value = mql.matches;
    mql.addEventListener("change", update);
  });

  onBeforeUnmount(() => {
    mql?.removeEventListener("change", update);
  });

  return matches;
}

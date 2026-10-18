/** 只允许站内路径，避免登录后的外部跳转。 */
export function safeRedirect(value: unknown): string {
  return typeof value === "string" &&
    value.startsWith("/") &&
    !value.startsWith("//") &&
    !/[\\\u0000-\u0020]/.test(value) &&
    !value.startsWith("/user/login")
    ? value
    : "/";
}

import http from "@/request";
export type HotSource = { number: number; title: string; url: string; publishedAt?: string; text: string };
export type HotQuestion = { stage: number; title: string; options: { key: string; value: string; score: number }[]; explanation: string; evidence: string; citations: number[] };
export type HotContent = { title: string; summary: string; category: string; eventDate: string; sources: HotSource[]; questions: HotQuestion[] };
export type HotCard = { id: string; title: string; summary: string; category: string; eventDate: string; version: number };
export type HotEditor = { id: string; status: string; revision: number; publishedVersion: number; content: HotContent };
export type HotReview = { title: string; selected: string; correctAnswer: string; explanation: string; evidence: string; correct: boolean; sources: HotSource[] };
export type HotResult = { requestId: string; stage: number; choices: string[]; correctCount: number; passed: boolean; reviews: HotReview[] };
export type HotAttempt = { id: string; topicId: string; title: string; version: number; stage: number; status: string; stars: number; correctCount: number; rewarded: boolean; draftChoices: string[]; questions: { title: string; options: { key: string; value: string }[] }[]; results: HotResult[] };
export type HotCall = { id: string; topicId?: string; kind: string; status: string; model: string; reservedTokens: number; inputTokens?: number; outputTokens?: number; estimatedFee?: number; errorMessage?: string; result?: unknown; createTime: string };
export type HotBudget = { enabled: boolean; day: string; calls: number; reservedTokens: number; maxCalls: number; maxTokens: number };
export type HotSearchResult = { title: string; url: string; summary: string; publishedAt?: string };
export const hotId = () => Array.from(crypto.getRandomValues(new Uint8Array(16)), n => n.toString(16).padStart(2, "0")).join("");
async function get<T>(path: string, params = {}): Promise<T> {
  const res = await http.get(`/api/hotspot/${path}`, { params });
  if (res.data.code !== 0) throw new Error(res.data.message || "请求失败");
  return res.data.data;
}
async function post<T>(path: string, body: unknown): Promise<T> {
  const res = await http.post(`/api/hotspot/${path}`, body);
  if (res.data.code !== 0) throw new Error(res.data.message || "请求失败");
  return res.data.data;
}
export const hotTopics = (page = 1, keyword = "") => get<HotCard[]>("topics", { page, keyword });
export const hotStart = (topicId: string, replay = false) => post<HotAttempt>("start", { topicId, replay });
export const hotAttempt = (id: string) => get<HotAttempt>("attempt", { id });
export const hotSaveChoices = (attemptId: string, stage: number, choices: string[]) => post<boolean>("choices", { attemptId, stage, choices });
export const hotSubmit = (attemptId: string, stage: number, choices: string[], requestId: string) => post<HotAttempt>("submit", { attemptId, stage, choices, requestId });
export const hotAdminTopics = () => get<HotEditor[]>("admin/topics");
export const hotSave = (content: HotContent, id?: string, revision = 0) => post<HotEditor>("admin/save", { content, id, revision });
export const hotPublish = (id: string, revision: number) => post<HotEditor>("admin/publish", { id, revision, reviewed: true });
export const hotOffline = (id: string, revision: number) => post<boolean>("admin/offline", { id, revision });
export const hotCalls = () => get<HotCall[]>("admin/calls");
export const hotBudget = () => get<HotBudget>("admin/budget");
export const hotQueue = (body: { requestId: string; kind: string; confirmed: boolean; topicId?: string; revision?: number; query?: string; url?: string }) => post<HotCall>("admin/queue", body);
export const hotCancel = (id: string) => post<boolean>("admin/cancel", { id });
export const hotReindex = () => post<boolean>("admin/reindex", {});
export const hotDemo = () => get<HotContent>("admin/demo");

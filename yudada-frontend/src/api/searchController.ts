import myAxios from "@/request";
import { AxiosPromise } from "axios";

export type SearchScope = "all" | "app" | "question";
export type SearchItem = {
  app: API.AppVO;
  matchedIn: string[];
  questionSnippets: string[];
};
export type SearchResult = {
  records: SearchItem[];
  total: number | string;
  totalExact: boolean;
  hasMore: boolean;
  nextCursor?: string;
  tookMs: number | string;
};
export type SearchRequest = {
  searchText: string;
  scope: SearchScope;
  pageSize: number;
  cursor?: string;
};
export const searchApps = (
  data: SearchRequest
): AxiosPromise<{
  code: number;
  data: SearchResult;
  message?: string;
}> => myAxios.post("/api/search/apps", data, { timeout: 15000 });

export const closeSearch = (cursor: string) =>
  myAxios.post("/api/search/close", { cursor }, { timeout: 5000 });

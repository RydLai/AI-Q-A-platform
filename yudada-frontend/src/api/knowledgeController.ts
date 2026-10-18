import myAxios from "@/request";
import { AxiosPromise } from "axios";
type Response<T> = { code: number; data: T; message?: string };
export type KnowledgeDocument = {
  id: string; fileName: string; characterCount: number; chunkCount: number;
  status: string; errorMessage?: string; createTime: string;
};
export type KnowledgeStatus = { enabled: boolean; configured: boolean; connected: boolean; message: string };
export type KnowledgeAnswer = {
  question: string; answer: string; grounded: boolean;
  sources: { number: number; documentId: string; fileName: string; chunkIndex: number; score: number; text: string }[];
};
export type KnowledgeQuestions = {
  grounded: boolean; message: string;
  questions: { title: string; options: { key: string; value: string; score: number }[]; citations: number[]; evidence: string }[];
  sources: KnowledgeAnswer["sources"];
};
export const listDocuments = (): AxiosPromise<Response<KnowledgeDocument[]>> =>
  myAxios.get("/api/knowledge/documents");
export const getKnowledgeStatus = (): AxiosPromise<Response<KnowledgeStatus>> =>
  myAxios.get("/api/knowledge/status");
export const checkKnowledge = (): AxiosPromise<Response<KnowledgeStatus>> =>
  myAxios.post("/api/knowledge/check");
export const uploadDocument = (file: File): AxiosPromise<Response<KnowledgeDocument>> => {
  const data = new FormData(); data.append("file", file);
  return myAxios.post("/api/knowledge/add", data, { timeout: 300000 });
};
export const deleteDocument = (documentId: string): AxiosPromise<Response<boolean>> =>
  myAxios.post("/api/knowledge/delete", { documentId });
export const askKnowledge = (question: string, documentIds: string[]): AxiosPromise<Response<KnowledgeAnswer>> =>
  myAxios.post("/api/knowledge/ask", { question, documentIds });
export const generateKnowledgeQuestions = (question: string, documentIds: string[], count: number): AxiosPromise<Response<KnowledgeQuestions>> =>
  myAxios.post("/api/knowledge/questions", { question, documentIds, count }, { timeout: 240000 });

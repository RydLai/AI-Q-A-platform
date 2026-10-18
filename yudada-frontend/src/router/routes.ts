import { RouteRecordRaw } from "vue-router";
import ACCESS_ENUM from "@/access/accessEnum";
const UserLayout = () => import("@/layouts/UserLayout.vue");
const noAuthPage = () => import("@/views/NoAuthPage.vue");
const UserRegisterPage = () => import("@/views/user/UserRegisterPage.vue");
const UserLoginPage = () => import("@/views/user/UserLoginPage.vue");
const AdminUserPage = () => import("@/views/admin/AdminUserPage.vue");
const AdminAppPage = () => import("@/views/admin/AdminAppPage.vue");
const AdminQuestionPage = () => import("@/views/admin/AdminQuestionPage.vue");
const AdminScoringResultPage = () =>
  import("@/views/admin/AdminScoringResultPage.vue");
const AdminUserAnswerPage = () =>
  import("@/views/admin/AdminUserAnswerPage.vue");
const HomePage = () => import("@/views/HomePage.vue");
const AppDetailPage = () => import("@/views/app/AppDetailPage.vue");
const AddScoringResultPage = () =>
  import("@/views/add/AddScoringResultPage.vue");
const AddAppPage = () => import("@/views/add/AddAppPage.vue");
const AiAddAppPage = () => import("@/views/add/AiAddAppPage.vue");
const AddQuestionPage = () => import("@/views/add/AddQuestionPage.vue");
const DoAnswerPage = () => import("@/views/answer/DoAnswerPage.vue");
const AnswerResultPage = () => import("@/views/answer/AnswerResultPage.vue");
const MyAnswerPage = () => import("@/views/answer/MyAnswerPage.vue");

export const routes: Array<RouteRecordRaw> = [
  { path: "/hotspots", name: "热点闯关", component: () => import("@/views/hotspot/HotspotListPage.vue") },
  { path: "/hotspot/:id", name: "热点挑战", component: () => import("@/views/hotspot/HotspotPlayPage.vue"), meta: { access: ACCESS_ENUM.USER, hideInMenu: true } },
  { path: "/admin/hotspots", name: "热点管理", component: () => import("@/views/admin/AdminHotspotPage.vue"), meta: { access: ACCESS_ENUM.ADMIN } },
  {
    path: "/search",
    name: "全站搜索",
    component: () => import("@/views/search/SearchPage.vue"),
  },
  {
    path: "/knowledge",
    name: "知识库问答",
    component: () => import("@/views/knowledge/KnowledgePage.vue"),
    meta: { access: ACCESS_ENUM.USER },
  },
  {
    path: "/",
    name: "主页",
    component: HomePage,
  },
  {
    path: "/add/app/",
    name: "创建应用",
    component: AddAppPage,
    meta: {
      access: ACCESS_ENUM.USER,
    },
  },
  {
    path: "/add/app_ai",
    name: "AI 创建应用",
    component: AiAddAppPage,
    meta: {
      access: ACCESS_ENUM.USER,
    },
  },
  {
    path: "/add/app/:id",
    name: "修改应用",
    props: true,
    component: AddAppPage,
    meta: {
      access: ACCESS_ENUM.USER,
      hideInMenu: true,
    },
  },
  {
    path: "/add/question/:appId",
    name: "创建题目",
    component: AddQuestionPage,
    props: true,
    meta: {
      access: ACCESS_ENUM.USER,
      hideInMenu: true,
    },
  },
  {
    path: "/add/scoring_result/:appId",
    name: "创建评分",
    component: AddScoringResultPage,
    props: true,
    meta: {
      access: ACCESS_ENUM.USER,
      hideInMenu: true,
    },
  },
  {
    path: "/app/detail/:id",
    name: "应用详情页",
    props: true,
    component: AppDetailPage,
    meta: {
      hideInMenu: true,
    },
  },
  {
    path: "/answer/do/:appId",
    name: "答题",
    component: DoAnswerPage,
    props: true,
    meta: {
      hideInMenu: true,
      access: ACCESS_ENUM.USER,
    },
  },
  {
    path: "/answer/result/:id",
    name: "答题结果",
    component: AnswerResultPage,
    props: true,
    meta: {
      hideInMenu: true,
      access: ACCESS_ENUM.USER,
    },
  },
  {
    path: "/answer/my",
    name: "我的答题",
    component: MyAnswerPage,
    meta: {
      access: ACCESS_ENUM.USER,
    },
  },
  {
    path: "/noAuth",
    name: "无权限",
    component: noAuthPage,
    meta: {
      hideInMenu: true,
    },
  },
  {
    path: "/admin/user",
    name: "用户管理",
    component: AdminUserPage,
    meta: {
      access: ACCESS_ENUM.ADMIN,
    },
  },
  {
    path: "/admin/app",
    name: "应用管理",
    component: AdminAppPage,
    meta: {
      access: ACCESS_ENUM.ADMIN,
    },
  },
  {
    path: "/admin/question",
    name: "题目管理",
    component: AdminQuestionPage,
    meta: {
      access: ACCESS_ENUM.ADMIN,
    },
  },
  {
    path: "/admin/scoring_result",
    name: "评分管理",
    component: AdminScoringResultPage,
    meta: {
      access: ACCESS_ENUM.ADMIN,
    },
  },
  {
    path: "/admin/user_answer",
    name: "回答管理",
    component: AdminUserAnswerPage,
    meta: {
      access: ACCESS_ENUM.ADMIN,
    },
  },
  {
    path: "/user",
    name: "用户",
    component: UserLayout,
    children: [
      {
        path: "/user/login",
        name: "用户登录",
        component: UserLoginPage,
      },
      {
        path: "/user/register",
        name: "用户注册",
        component: UserRegisterPage,
      },
    ],
    meta: {
      hideInMenu: true,
    },
  },
];

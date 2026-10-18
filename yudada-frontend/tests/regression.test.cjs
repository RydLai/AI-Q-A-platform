const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");
const ts = require("typescript");
const { parse, compileScript } = require("@vue/compiler-sfc");
const vue = require("vue");
const root = path.resolve(__dirname, "../src");
const response = (data) => Promise.resolve({ data: { code: 0, data } });
const flush = () => new Promise((resolve) => setImmediate(resolve));
const notice = { error() {}, warning() {}, info() {}, success() {} };
function knowledgeComponent(api = {}) {
  return component("views/knowledge/KnowledgePage.vue", { "@/api/knowledgeController": {
    listDocuments: () => response([]), getKnowledgeStatus: () => response({configured:true}), ...api,
  }});
}
test("knowledge rejects unsupported or oversized upload before API call", async () => {
  let calls = 0;
  const c = knowledgeComponent({ uploadDocument: () => { calls++; return response({}); } });
  await c.state.upload({name:"image.exe",size:20});
  await c.state.upload({name:"large.pdf",size:11*1024*1024});
  assert.equal(calls,0); assert.equal(c.state.uploading.value,false); c.stop();
});
test("knowledge needs ready documents and blocks repeated in-flight question", async () => {
  let calls=0, resolve;
  const c=knowledgeComponent({askKnowledge:()=>{calls++;return new Promise(r=>resolve=r);}});
  c.state.status.value={configured:true}; c.state.question.value="question";
  await c.state.ask(); assert.equal(calls,0);
  c.state.documents.value=[{id:"a",status:"READY"}];
  const pending=c.state.ask(); await c.state.ask(); assert.equal(calls,1);
  resolve({data:{code:0,data:{answer:"fact [1]",grounded:true,sources:[]}}}); await pending;
  assert.equal(c.state.asking.value,false); c.stop();
});
test("knowledge errors clear loading and stale answers for retry", async () => {
  const c=knowledgeComponent({askKnowledge:async()=>{throw new Error("offline");}});
  c.state.status.value={configured:true}; c.state.question.value="question";
  c.state.documents.value=[{id:"a",status:"READY"}]; c.state.answer.value={answer:"stale"};
  await c.state.ask(); assert.equal(c.state.asking.value,false); assert.equal(c.state.answer.value,undefined); c.stop();
});
test("knowledge refresh removes selected unavailable documents", async () => {
  const c=knowledgeComponent({listDocuments:()=>response([{id:"a",status:"FAILED"},{id:"b",status:"READY"}])});
  c.state.selected.value=["a","b","removed"]; await c.state.refresh();
  assert.deepEqual(Array.from(c.state.selected.value),["b"]); c.stop();
});
test("knowledge question generation sends count and document scope once", async () => {
  const sent=[];let resolve;
  const c=knowledgeComponent({generateKnowledgeQuestions:(...args)=>{sent.push(args);return new Promise(r=>resolve=r);}});
  c.state.status.value={configured:true};c.state.documents.value=[{id:"owned",status:"READY"}];c.state.selected.value=["owned"];
  c.state.question.value=" 配额规范 ";c.state.questionCount.value=2;
  const pending=c.state.generateQuestions();await c.state.generateQuestions();
  assert.equal(sent.length,1);assert.equal(sent[0][0],"配额规范");assert.deepEqual(Array.from(sent[0][1]),["owned"]);assert.equal(sent[0][2],2);
  resolve({data:{code:0,data:{grounded:true,questions:[],sources:[]}}});await pending;
  assert.equal(c.state.generating.value,false);assert.equal(JSON.parse(c.state.questionsJson.value).grounded,true);c.stop();
});
test("knowledge question generation rejects invalid count and clears failures", async () => {
  let calls=0;const c=knowledgeComponent({generateKnowledgeQuestions:async()=>{calls++;throw new Error("invalid output");}});
  c.state.status.value={configured:true};c.state.documents.value=[{id:"owned",status:"READY"}];c.state.question.value="topic";
  c.state.questionCount.value=11;await c.state.generateQuestions();assert.equal(calls,0);
  c.state.questionCount.value=2;c.state.generated.value={grounded:true};await c.state.generateQuestions();
  assert.equal(calls,1);assert.equal(c.state.generating.value,false);assert.equal(c.state.generated.value,undefined);c.stop();
});
function evaluate(source, stubs, globals = {}) {
  const compiled = ts.transpileModule(source, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
      esModuleInterop: true,
    },
  }).outputText;
  const module = { exports: {} };
  const requireStub = (id) => {
    if (id === "vue") return vue;
    if (id === "@arco-design/web-vue/es/message")
      return { __esModule: true, default: notice };
    if (id === "@arco-design/web-vue") return { Message: notice };
    if (!(id in stubs)) throw new Error("Missing test dependency: " + id);
    return stubs[id];
  };
  vm.runInNewContext(compiled, {
    require: requireStub,
    module,
    exports: module.exports,
    console,
    Error,
    URLSearchParams,
    ...globals,
  });
  return module.exports;
}
function component(file, stubs, props = {}, globals = {}) {
  const scope = vue.effectScope();
  const descriptor = parse(
    fs.readFileSync(path.join(root, file), "utf8")
  ).descriptor;
  const source = compileScript(descriptor, { id: "regression" }).content;
  const definition = evaluate(source, stubs, globals).default;
  const state = scope.run(() =>
    definition.setup(vue.reactive(props), { expose() {} })
  );
  return { state, stop: () => scope.stop() };
}
function answerComponent(api) {
  return component(
    "views/answer/DoAnswerPage.vue",
    {
      "vue-router": { useRouter: () => ({ push: async () => {} }) },
      "@/api/appController": {
        getAppVoByIdUsingGet: () => response({ appName: "测试" }),
      },
      "@/api/questionController": {
        listQuestionVoByPageUsingPost: () => response({ records: [] }),
      },
      "@/api/userAnswerController": api,
    },
    { appId: "10" }
  );
}
test("empty question response is handled without indexing records[0]", async () => {
  const c = answerComponent({});
  await flush();
  assert.equal(c.state.questionContent.value.length, 0);
  c.stop();
});
test("failed submission clears loading and retry keeps the same id", async () => {
  const sent = [];
  let generated = 0;
  const c = answerComponent({
    generateUserAnswerIdUsingGet: () => {
      generated++;
      return response("1234567890123456789");
    },
    addUserAnswerUsingPost: async (body) => {
      sent.push(body);
      if (sent.length === 1) throw new Error("timeout");
      return { data: { code: 0, data: body.id } };
    },
  });
  await flush();
  c.state.questionContent.value = [
    {
      title: "题目",
      options: [
        { key: "A", value: "一" },
        { key: "B", value: "二" },
      ],
    },
  ];
  c.state.answerList.push("A");
  await c.state.doSubmit();
  assert.equal(c.state.submitting.value, false);
  await c.state.doSubmit();
  assert.equal(generated, 1);
  assert.equal(sent.length, 2);
  assert.equal(sent[0].id, sent[1].id);
  c.stop();
});
test("incomplete answers do not send a scoring request", async () => {
  let calls = 0;
  const c = answerComponent({
    generateUserAnswerIdUsingGet: () => {
      calls++;
      return response("1");
    },
  });
  await flush();
  c.state.questionContent.value = [
    {
      title: "题目",
      options: [
        { key: "A", value: "一" },
        { key: "B", value: "二" },
      ],
    },
  ];
  await c.state.doSubmit();
  assert.equal(calls, 0);
  c.stop();
});
test("unauthenticated guard returns one login redirect preserving the full route", async () => {
  let guard;
  evaluate(fs.readFileSync(path.join(root, "access/index.ts"), "utf8"), {
    "@/router": {
      __esModule: true,
      default: {
        beforeEach(fn) {
          guard = fn;
        },
      },
    },
    "@/store/userStore": {
      useLoginUserStore: () => ({
        loginUser: {},
        fetchLoginUser: async () => {},
      }),
    },
    "@/access/accessEnum": {
      __esModule: true,
      default: { NOT_LOGIN: "notLogin", USER: "user" },
    },
    "@/access/checkAccess": { __esModule: true, default: () => false },
  });
  const result = await guard({
    fullPath: "/answer/do/10?q=1&x=2",
    meta: { access: "user" },
  });
  assert.equal(result.path, "/user/login");
  assert.equal(result.query.redirect, "/answer/do/10?q=1&x=2");
});
test("login redirects accept internal paths and reject external or malformed targets", () => {
  const { safeRedirect } = evaluate(
    fs.readFileSync(path.join(root, "utils/safeRedirect.ts"), "utf8"),
    {}
  );
  assert.equal(safeRedirect("/answer/do/10?q=1"), "/answer/do/10?q=1");
  for (const url of [
    "https://example.com",
    "//example.com",
    "/\\example.com",
    "/user/login",
    "/ bad",
  ])
    assert.equal(safeRedirect(url), "/");
});
test("home search routes keyword to site search while browsing remains paginated", async () => {
  const requests = [];
  const navigations = [];
  const scope = vue.effectScope();
  const c = component("views/HomePage.vue", {
    "vue-router": { useRouter: () => ({ push: target => navigations.push(target) }) },
    "@/components/AppCard.vue": { __esModule: true, default: {} },
    "@/api/appController": {
      listAppVoByPageUsingPost: (params) => {
        requests.push(params);
        return response({ records: [], total: 0 });
      },
    },
    "@/constant/app": { REVIEW_STATUS_ENUM: { PASS: 1 } },
  });
  await flush();
  c.state.searchParams.value.current = 3;
  c.state.searchText.value = "Java";
  c.state.onSearch();
  await flush();
  assert.equal(navigations.at(-1).path, "/search");
  assert.equal(navigations.at(-1).query.q, "Java");
  assert.equal(requests.at(-1).searchText, undefined);
  c.stop();
  scope.stop();
});

function searchComponent(api = {}, query = { q: "Java" }) {
  const route = vue.reactive({ query });
  const closed = [], navigations = [];
  const c = component("views/search/SearchPage.vue", {
    "@/api/hotspotController": { hotTopics: async () => [] },
    "vue-router": { useRoute: () => route, useRouter: () => ({ push: target => { navigations.push(target); route.query = target.query; } }) },
    "@/api/searchController": { searchApps: () => response({records:[],total:"0",totalExact:true,hasMore:false}), closeSearch: token => {closed.push(token);return Promise.resolve();}, ...api },
  });
  return {...c, route, closed, navigations};
}
test("site search ignores stale responses and closes their snapshots", async () => {
  const pending = [];
  const c = searchComponent({searchApps: request => new Promise(resolve => pending.push({request,resolve}))});
  c.route.query = {q:"Python",scope:"question"}; await flush();
  assert.equal(pending.length,2);
  pending[1].resolve({data:{code:0,data:{records:[{app:{id:"2"},matchedIn:[],questionSnippets:[]}],total:"1",totalExact:true,hasMore:false}}});await flush();
  pending[0].resolve({data:{code:0,data:{records:[{app:{id:"1"}}],total:99,hasMore:true,nextCursor:"stale"}}});await flush();
  assert.equal(c.state.records.value[0].app.id,"2");assert.equal(c.state.total.value,1);
  assert.ok(c.closed.includes("stale"));assert.equal(c.state.loading.value,false);c.stop();
});
test("site search loads cursors once, deduplicates apps, and resets on scope change", async () => {
  const calls=[];
  const c=searchComponent({searchApps: request => { calls.push(request);return response({records:[{app:{id:"9007199254740999"},matchedIn:["question"],questionSnippets:["<script>plain</script>"]}],total:"3",totalExact:true,hasMore:calls.length===1,nextCursor:calls.length===1?"cursor1":undefined}); }});
  await flush();const page=c.state.loadMore();await c.state.loadMore();await page;
  assert.equal(calls.length,2);assert.equal(calls[1].cursor,"cursor1");assert.equal(c.state.records.value.length,1);
  c.state.scope.value="question";c.state.changeScope();await flush();
  assert.equal(calls.at(-1).cursor,undefined);assert.equal(calls.at(-1).scope,"question");c.stop();
});
test("site search clears loading after errors and can retry", async () => {
  let calls=0;
  const c=searchComponent({searchApps:async()=>{calls++;if(calls===1)throw new Error("offline");return response({records:[],total:0,totalExact:true,hasMore:false});}});
  await flush();assert.equal(c.state.loading.value,false);assert.equal(c.state.error.value,"offline");
  await c.state.startSearch();assert.equal(c.state.error.value,"");assert.equal(c.state.loading.value,false);c.stop();
});

function hotspotComponent(api = {}) {
  let id = 0;
  return component("views/hotspot/HotspotPlayPage.vue", {
    "vue-router": { useRoute: () => ({ params: { id: "topic" } }) },
    "@/api/hotspotController": { hotId: () => `submission${++id}`, ...api },
  });
}
const hotAttemptFixture = () => ({ id: "attempt", topicId: "topic", title: "演示", version: 1, stage: 1, status: "ACTIVE", draftChoices: [], questions: [], results: [] });
test("hotspot submission retries keep the request ID and block duplicate in-flight submissions", async () => {
  const requests=[];let resolve;
  const c=hotspotComponent({hotSubmit: (...args) => { requests.push(args); return requests.length === 1 ? Promise.reject(new Error("timeout")) : new Promise(r => resolve=r); }});
  c.state.apply(hotAttemptFixture(),false);c.state.choices.value=["A","B","C"];
  await c.state.submit();const next=c.state.submit();await flush();await c.state.submit();
  assert.equal(requests.length,2);assert.equal(requests[0][3],requests[1][3]);
  resolve({...hotAttemptFixture(),stage:2});await next;assert.equal(c.state.submitting.value,false);c.stop();
});
test("hotspot incomplete selections never submit and saved choices are restored", async () => {
  let calls=0;const c=hotspotComponent({hotSubmit:async()=>{calls++;return hotAttemptFixture();}});
  c.state.apply({...hotAttemptFixture(),draftChoices:["A","","C"]},false);await c.state.submit();
  assert.equal(calls,0);assert.deepEqual(Array.from(c.state.choices.value),["A","","C"]);c.stop();
});
test("hotspot selections save in order before submitting the whole stage", async () => {
  const order=[];const c=hotspotComponent({hotSaveChoices:async(id,stage,choices)=>order.push([...choices]),hotSubmit:async()=>{order.push("submit");return {...hotAttemptFixture(),stage:2};}});
  c.state.apply(hotAttemptFixture(),false);c.state.choices.value=["A","B","C"];c.state.saveProgress();await c.state.submit();
  assert.equal(order.length,2);assert.equal(order[1],"submit");c.stop();
});
test("hotspot admin confirmation cannot queue an unapproved operation", async () => {
  let calls=0;
  const c=component("views/admin/AdminHotspotPage.vue",{"@/api/hotspotController":{hotQueue:async()=>{calls++;},hotId:()=>"fake"}}, {}, {setInterval,clearInterval});
  await c.state.queue();assert.equal(calls,0);assert.equal(c.state.queuing.value,false);c.stop();
});

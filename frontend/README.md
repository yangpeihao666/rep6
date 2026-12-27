# 中央厨房 MES 前端

车间平板优先的 Vue 3 + Vite + TypeScript 单页应用。与订货前端的差异：订货是桌面管理 + 门店 H5，
MES 以**横屏平板车间触控**为第一形态——大按钮（≥56px 触控、执行页 72px）、大字号、扫码录入、PWA 可安装；
管理端（计划/主数据/报表/追溯）与车间端（工单执行大按钮流程）同应用双形态，按角色显隐菜单。

依赖仅 `vue` + `vue-router`（版本对齐门户/订货前端，离线可装），不引 UI 库以便触控定制。

## 运行

```bash
npm install
npm run dev        # http://localhost:5176
npm run typecheck  # vue-tsc
npm test           # Vitest 单测
npm run build      # 类型检查 + 生产构建（dist/）
```

## 后端连接

- 后端地址：`localStorage(mes.apiBase)`（登录页可改）> `VITE_API_BASE` > 默认 `http://localhost:8084`；
  设为空字符串走同源 `/api`（vite 代理或 nginx 反代）。
- 契约：Result 信封 `{code,msg,data}`（code=0/200 成功），鉴权头 `Authorization: Bearer <token>`，401 自动回登录页。
- 接口封装集中在 `src/api/mes.ts`（唯一对齐点）：auth / dashboard / master(lines|workstations|equipment|shifts|processes) /
  plans / work-orders / quality(+samples) / trace / reports(cost|oee|team) / integration。
  后端并行开发中，列表响应兼容数组或 `{records|list|rows,total}` 分页壳，行字段多别名防御性读取
  （`utils/format.ts` 的 `pick*`）；写操作 payload 字段名按领域常见命名，完工登记良品/不良品双写别名，联调后可收紧。

## 角色与落地页

`ADMIN / PRODUCTION_MANAGER / OPERATOR / QUALITY / READONLY`：菜单与路由按角色显隐（`stores/auth.ts` 权限表），
READONLY 全程只读无写按钮。纯操作员登录直达车间工单页，纯质检直达质检判定，管理角色进工作台。

## 车间执行流程

工单执行页大按钮顺序即流程：下达 → 投料扫码 → 开始加工 → 工序逐道报工 → 送质检 → 完工登记产出 → 关闭，
暂停/恢复/取消随时可用（带原因）。CCP 工序必须录入实测值，超控制限即时**红闪**预警（判定含边界，
最终处置以后端/质检为准）；产出登记良品率即时计算。

## 扫码

- **扫码枪（主路径）**：键盘楔入模式，聚焦扫码框后扫码、回车提交（枪需配置回车后缀），`ScanInput` 组件统一处理；
  用于工单直达、投料批次、留样批次、追溯批次。
- **摄像头（可选增强）**：`BarcodeDetector` + `getUserMedia` 可用时（Chrome/Android 平板）显示「摄像头扫码」，
  不支持（如 iOS Safari）自动隐藏降级，不报错。

## PWA

- `public/manifest.webmanifest` + 图标（192/512 PNG + SVG）：可安装到平板桌面，standalone 全屏运行。
- `public/sw.js`：静态壳 cache-first（断网可打开应用壳）、导航 network-first 回退缓存壳、
  **`/api` 永不缓存**（生产数据必须实时，断网明确报错不给旧数据）。发版递增 `CACHE_VERSION` 清旧壳。
- Service Worker 仅生产构建注册；安装需 HTTPS 或 localhost（浏览器安全策略）。

## 集团统一登录（OIDC）

授权码 + PKCE 手写（零依赖，与 ERP 前端同模式），client = `mes`。配置见 `.env.example`：
未配置 `VITE_OIDC_ISSUER` 时登录页统一登录按钮禁用并说明，账密登录不受影响。
回调默认站点根路径（hash 路由 redirect_uri 不能带 fragment），Keycloak mes client 的
Valid redirect URIs 需登记该地址；换得 access_token 后调 `GET /api/auth/me` 取用户与角色
（后端需按 iss 校验 Keycloak token），refresh_token 不落盘。

## 路由与 URL 状态

hash 路由（静态托管免 rewrite）；列表筛选/tab/批次号进 URL query（`utils/urlState.ts`），
刷新、后退、分享链接不丢条件；详情独立页（计划详情、工单执行）。

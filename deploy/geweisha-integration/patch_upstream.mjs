#!/usr/bin/env node
/**
 * 戈帷杀一体包幂等补丁（私有产区，GPL-3.0 合规派生）。
 *
 * 输入：上游 libnoname/noname v1.11.7 解压目录（如 noname-1.11.7/）
 * 改动仅限挂接入口与命名，不触碰对局界面、规则内核、武将技能、结算与联机协议：
 *   1. 扩展管理菜单加「戈帷杀 · 扩展中心」入口，加载同一套三合一设置面板
 *      （一键导入 / 扩展市场 / 网盘连接器）；
 *   2. 首启致谢与 GPL-3.0 开源义务弹窗；
 *   3. 独立应用名与包名（com.geweisha.game / 戈帷杀），保留上游版权与许可。
 *
 * 用法：node patch_upstream.mjs --upstream <解压目录> [--patch-dir <本目录>]
 */
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const args = process.argv.slice(2);
function arg(k, def) {
  const i = args.indexOf(k);
  return i >= 0 && args[i + 1] ? args[i + 1] : def;
}
const PATCH_DIR = arg("--patch-dir", path.dirname(fileURLToPath(import.meta.url)));
const ROOT = arg("--upstream", "");
if (!ROOT || !fs.existsSync(path.join(ROOT, "apps/core/noname/ui/create/menu/pages/exetensionMenu.js"))) {
  console.error("请传 --upstream 指向 libnoname/noname v1.11.7 解压根目录");
  process.exit(2);
}

const report = { upstream: ROOT, patchDir: PATCH_DIR, changes: [], alreadyApplied: [] };
function edit(rel, fn) {
  const f = path.join(ROOT, rel);
  if (!fs.existsSync(f)) throw new Error("缺少上游文件：" + rel);
  const before = fs.readFileSync(f, "utf8");
  const after = fn(before);
  if (after !== before) {
    fs.writeFileSync(f, after, "utf8");
    report.changes.push(rel);
  } else {
    report.alreadyApplied.push(rel);
  }
}
function copyTo(rel) {
  const dst = path.join(ROOT, rel);
  fs.mkdirSync(path.dirname(dst), { recursive: true });
  fs.copyFileSync(path.join(PATCH_DIR, path.basename(rel)), dst);
  report.changes.push(rel + " (copy)");
}

// 1. 扩展管理菜单：追加「戈帷杀 · 扩展中心」标签（三合一设置面板）
const EXT_MENU = "apps/core/noname/ui/create/menu/pages/exetensionMenu.js";
const BEGIN = "\t// GEWEISHA SETTINGS BEGIN";
const END = "\t// GEWEISHA SETTINGS END";
const INJECT = [
  BEGIN,
  "\t(function () {",
  '\t\tvar gwNode = ui.create.div(".menubutton.large", "戈帷杀 · 扩展中心", start.firstChild, clickMode);',
  '\t\tgwNode.mode = "geweisha_console";',
  "\t\tgwNode._initLink = function () {",
  '\t\t\tvar pane = ui.create.div(".geweisha-console");',
  '\t\t\tpane.style.cssText = "position:relative;width:100%;height:100%;min-height:560px;background:#0B0E16";',
  '\t\t\tvar frame = document.createElement("iframe");',
  '\t\t\tframe.src = "./geweisha_settings.html";',
  '\t\t\tframe.title = "戈帷杀扩展中心";',
  '\t\t\tframe.style.cssText = "display:block;width:100%;height:100%;min-height:560px;border:0;background:#0B0E16";',
  "\t\t\tpane.appendChild(frame);",
  "\t\t\tthis.link = pane;",
  "\t\t};",
  "\t})();",
  END,
].join("\n");
edit(EXT_MENU, (s) => {
  if (s.includes(BEGIN)) return s;
  const skipAnchor = '\t\t\tvar node = start.firstChild.childNodes[i];\n\t\t\tif (node.mode == "get") {';
  if (s.includes(skipAnchor)) {
    s = s.replace(skipAnchor, skipAnchor.replace('\n\t\t\tif (node.mode == "get") {', '\n\t\t\tif (node.mode === "geweisha_console") continue;\n\t\t\tif (node.mode == "get") {'));
  }
  const tailAnchor = "\trightPane.appendChild(active.link);\n\tupdateNodes();\n};";
  if (!s.includes(tailAnchor)) throw new Error("上游扩展菜单尾部锚点未匹配，请核对 v1.11.7 源码");
  return s.replace(tailAnchor, INJECT + "\n" + tailAnchor);
});

// 2. 首启致谢与开源义务弹窗 + 独立标题
edit("apps/core/index.html", (s) => {
  let out = s.replace("<title>无名杀</title>", "<title>戈帷杀</title>");
  if (!out.includes('./credits.js')) {
    out = out.replace("</head>", '\t<script src="./credits.js" defer></script>\n</head>');
  }
  return out;
});

// 3. 独立包名与应用名（保留上游 GPL-3.0 模块 name / LICENSE / 署名）
edit("apps/mobile/capacitor.config.ts", (s) =>
  s.replace('appId: "com.libnoname.noname"', 'appId: "com.geweisha.game"')
   .replace('appName: "noname"', 'appName: "戈帷杀"'));
edit("apps/core/package.json", (s) => s.replace('"productName": "无名杀"', '"productName": "戈帷杀"'));

// 4. 静态面板与致谢脚本进入 Vite public/，构建时原样拷贝到 dist 根
copyTo("apps/core/public/geweisha_settings.html");
copyTo("apps/core/public/credits.js");

console.log(JSON.stringify(report, null, 2));

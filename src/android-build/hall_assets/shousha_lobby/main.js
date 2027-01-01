// main.js — 占位版大厅 demo 入口
// window.decadeUIPath 让 getLobbyBase() 指向 demo 树内的 assets/lobby/
window.decadeUIPath = './';

import { lib } from './noname-stub.js';
import { registerShoushaLobbySplash, LOBBY_SPLASH_ID } from './src/shousha/shoushaLobby.js';

registerShoushaLobbySplash();
const splash = lib.onloadSplashes.find(s => s && s.id === LOBBY_SPLASH_ID);
if (!splash) {
	document.body.textContent = '[demo] 注册手杀大厅启动页失败';
	throw new Error('registerShoushaLobbySplash failed');
}

const node = document.getElementById('splash-root');
const resolve = mode => {
	// 真机：把大厅选择的模式交给 libGDX/core 原生引擎真正开局（隐藏大厅 WebView → MatchSession）
	try {
		const bridge = window.GeweishaBridge;
		if (bridge && typeof bridge.startMatch === 'function') {
			const playerCount = inferPlayerCount(mode);
			console.log('[shousha] startMatch via bridge:', mode, playerCount);
			bridge.startMatch(String(mode || 'identity'), playerCount);
			return;
		}
	} catch (err) {
		console.error('[shousha] startMatch bridge failed:', err);
	}
	// 纯浏览器预览（无原生桥接）仅记录
	console.log('[demo] splash resolve mode =', mode);
};

function inferPlayerCount(mode) {
	if (mode === 'single' || mode === 'duel') return 2;
	if (mode === 'versus') return window.__shoushaRankedMode ? 4 : 4;
	if (mode === 'boss' || mode === 'challenge') return 4;
	return 8;
}

try {
	await splash.init(node, resolve);
	console.log('[demo] lobby inited');
} catch (err) {
	console.error('[demo] init failed', err);
	document.title = '[demo] init failed: ' + err.message;
}

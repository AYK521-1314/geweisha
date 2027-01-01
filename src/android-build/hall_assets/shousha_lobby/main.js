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
	// 真实引擎中此处将切换到对应游戏模式；demo 仅记录
	console.log('[demo] splash resolve mode =', mode);
};

try {
	await splash.init(node, resolve);
	console.log('[demo] lobby inited');
} catch (err) {
	console.error('[demo] init failed', err);
	document.title = '[demo] init failed: ' + err.message;
}

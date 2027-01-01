// noname-stub.js — 「原创占位版大厅 demo」的 noname 引擎桩
// 仅提供 shousha 骨架启动页 / 图鉴 / 禁用管理 / 音频所需的最小 API 面，
// 让 GPL-3.0 大厅代码脱离无名杀引擎在纯浏览器环境渲染。
function makeFallback(name = 'noname-stub') {
	const fn = function (...args) {
		console.debug(`[${name}] fallback call`, args.length, 'args');
		return fn;
	};
	return new Proxy(fn, {
		get(target, prop) {
			if (prop === Symbol.toPrimitive) return () => '';
			if (prop === 'toString') return () => `[${name}]`;
			if (prop === 'then') return undefined; // 防止被当 thenable
			if (!(prop in target)) target[prop] = makeFallback(`${name}.${String(prop)}`);
			return target[prop];
		},
		apply(target, thisArg, args) {
			console.debug(`[${name}] fallback call`, args.length, 'args');
			return target;
		},
	});
}

export const lib = makeFallback('lib');
lib.assetURL = './';
lib.configprefix = '';
lib.layoutfixed = [];
lib.onloadSplashes = [];
lib.mode = {};
lib.imported = { character: {} };
lib.config = {
	layout: 'default',
	all: { characters: [] },
	characters: [],
	banned: [],
};

export const game = makeFallback('game');
game.documentZoom = 1;
game.layout = 'default';
game.saveConfig = function (key, val, mode) {
	try {
		if (mode !== undefined) {
			(lib.config[mode] ??= {});
			lib.config[mode][key] = val;
		} else {
			lib.config[key] = val;
		}
	} catch { /* 忽略 */ }
	console.debug('[game.saveConfig]', key, mode ?? '(global)');
};
game.reload = function () {
	console.log('[game.reload] demo stub — no engine reload');
};

export const ui = makeFallback('ui');
ui.css = { layout: null };

export const get = makeFallback('get');
export const _status = makeFallback('_status');

export default { lib, game, ui, get, _status };

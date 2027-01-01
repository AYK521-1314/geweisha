/**
 * 官方无名杀联机服务端（libnoname/noname, packages/server/src/server/createServer.ts）
 * 上游提交：15c898ce02fef4fe9c0da7aba7b2e6dd3b255b29（v1.11.7 同系）
 * 上游许可：packages/server/package.json 声明 ISC；主仓 GPL-3.0（两者署名均保留）
 *
 * 协议纪律：大厅/房间/心跳/转发逻辑与上游逐条一致，不自研对局同步协议。
 * [M27+] 为部署到 Render 免费实例所做的运维补充：HTTP /api/health、连接/房间/消息限流、
 * 以及一条不改变对局逻辑的 extRoster 控制消息（供「双方扩展一致性提示」使用）。
 */
import { createServer as createHttpServer } from "node:http";
import { WebSocketServer } from "ws";

const UPSTREAM = "libnoname/noname@15c898ce02fef4fe9c0da7aba7b2e6dd3b255b29";

export function createServer(options = {}) {
	const port = options.port ?? 8080;
	// [M27+] 免费实例防滥用限额（均为环境变量可覆盖）
	const maxClients = options.maxClients ?? 160;
	const maxRooms = options.maxRooms ?? 48;
	const maxRoomMembers = options.maxRoomMembers ?? 8;
	const maxPerIp = options.maxPerIp ?? 6;
	const ipWindowMs = options.ipWindowMs ?? 10_000;
	const maxMsgPerSec = options.maxMsgPerSec ?? 120;
	const maxRosterBytes = options.maxRosterBytes ?? 16_384;
	const healthPath = options.healthPath ?? "/api/health";

	const clients = new Map();
	const rooms = new Map();
	const events = [];
	// [M27+] 限流状态
	const ipConnects = new Map();
	const ipActive = new Map();

	const bannedKeys = new Set();
	const bannedIps = new Set();
	const bannedKeyWords = [];

	let wss;
	let httpServer;

	const clearClientTimers = (client) => {
		clearTimeout(client.keyCheck);
		clearInterval(client.heartbeat);
	};

	const util = {
		nickname(str) {
			return typeof str === "string" ? str.slice(0, 12) : "无名玩家";
		},

		isBanned(str) {
			return bannedKeyWords.some(k => str.includes(k));
		},

		sendl(client, ...args) {
			try {
				client.send(JSON.stringify(args));
			} catch {
				client.close();
			}
		},

		newId() {
			return Math.floor(1e9 + Math.random() * 9e9).toString();
		},

		buildRoomList() {
			const roomList = [];
			const clientCount = new Map();

			rooms.forEach((room, key) => clientCount.set(key, 0));

			clients.forEach(c => {
				if (c.room && !c.servermode) {
					const key = c.room.key;
					clientCount.set(key, (clientCount.get(key) || 0) + 1);
				}
			});

			rooms.forEach((room, key) => {
				const count = clientCount.get(key) || 0;
				if (room.servermode) {
					roomList.push("server");
				} else if (room.owner && room.config) {
					if (count === 0) {
						util.sendl(room.owner, "reloadroom");
					}
					roomList.push([room.owner.nickname, room.owner.avatar, room.config, count, room.key]);
				}
			});

			return roomList;
		},

		buildClientList() {
			const out = [];
			clients.forEach(c => {
				out.push([c.nickname, c.avatar, !c.room, c.status, c.wsid, c.onlineKey]);
			});
			return out;
		},

		updateRooms() {
			const roomList = util.buildRoomList();
			const clientList = util.buildClientList();
			clients.forEach(c => {
				if (!c.room) util.sendl(c, "updaterooms", roomList, clientList);
			});
		},

		updateClients() {
			const list = util.buildClientList();
			clients.forEach(c => {
				if (!c.room) util.sendl(c, "updateclients", list);
			});
		},

		checkEvents() {
			const now = Date.now();
			for (let i = 0; i < events.length; i++) {
				if (events[i].utc <= now) {
					events.splice(i--, 1);
				}
			}
			return events;
		},

		updateEvents() {
			util.checkEvents();
			clients.forEach(c => {
				if (!c.room) util.sendl(c, "updateevents", events);
			});
		},
	};

	const handlers = {
		create(client, key, nickname, avatar, config, mode) {
			if (client.onlineKey !== key) return;
			// [M27+] 房间数上限
			if (!rooms.has(key) && rooms.size >= maxRooms) {
				return util.sendl(client, "denied", "服务器房间已满，请稍后再试");
			}

			client.nickname = util.nickname(nickname);
			client.avatar = avatar;

			const room = { key, owner: client };
			rooms.set(key, room);

			client.room = room;
			delete client.status;

			util.sendl(client, "createroom", key);
			util.updateRooms();
		},

		enter(client, key, nickname, avatar) {
			const room = rooms.get(key);
			if (!room) return util.sendl(client, "enterroomfailed");

			// [M27+] 单房间人数上限（对齐本体 8 人上限与 Supabase rooms_capacity_check）
			let memberCount = 0;
			clients.forEach(c => {
				if (c.room === room && !c.servermode) memberCount++;
			});
			if (memberCount >= maxRoomMembers) {
				return util.sendl(client, "denied", "number");
			}

			client.nickname = util.nickname(nickname);
			client.avatar = avatar;
			client.room = room;
			delete client.status;

			if (!room.owner) return util.sendl(client, "enterroomfailed");

			if (!room.config || (room.config.gameStarted && (!room.config.observe || !room.config.observeReady))) {
				return util.sendl(client, "enterroomfailed");
			}

			client.owner = room.owner;
			util.sendl(room.owner, "onconnection", client.wsid);
			// [M27+] 把房间内已上报的扩展清单推给新加入者，便于建房/加入即比对
			clients.forEach(c => {
				if (c.room === room && c !== client && c.extRoster) {
					util.sendl(client, "extRoster", c.wsid, room.key, c.extRoster);
				}
			});
			util.updateRooms();
		},

		changeAvatar(client, nickname, avatar) {
			client.nickname = util.nickname(nickname);
			client.avatar = avatar;
			util.updateClients();
		},

		key(client, id) {
			if (!id || typeof id !== "object") {
				util.sendl(client, "denied", "key");
				return client.close();
			}
			if (bannedKeys.has(id[0])) {
				bannedIps.add(client.clientIp);
				return client.close();
			}
			client.onlineKey = id[0];
			clearTimeout(client.keyCheck);
		},

		events(client, cfg, id, type) {
			if (bannedKeys.has(id) || typeof id !== "string" || client.onlineKey !== id) {
				bannedIps.add(client.clientIp);
				client.close();
				return;
			}

			let changed = false;
			const now = Date.now();

			if (typeof cfg === "string") {
				for (let ev of events) {
					if (ev.id === cfg) {
						if (type === "join" && !ev.members.includes(id)) {
							ev.members.push(id);
							changed = true;
						}
						if (type === "leave") {
							const idx = ev.members.indexOf(id);
							if (idx !== -1) {
								ev.members.splice(idx, 1);
								if (ev.members.length === 0) {
									const index = events.indexOf(ev);
									events.splice(index, 1);
								}
								changed = true;
							}
						}
					}
				}
			} else if (cfg && typeof cfg === "object" && "utc" in cfg && "day" in cfg && "hour" in cfg && "content" in cfg) {
				if (events.length >= 20) util.sendl(client, "eventsdenied", "total");
				else if (cfg.utc <= now) util.sendl(client, "eventsdenied", "time");
				else if (util.isBanned(cfg.content)) util.sendl(client, "eventsdenied", "ban");
				else {
					const item = {
						...cfg,
						nickname: util.nickname(cfg.nickname),
						avatar: cfg.avatar || "caocao",
						creator: id,
						id: util.newId(),
						members: [id],
					};
					events.unshift(item);
					changed = true;
				}
			}

			if (changed) util.updateEvents();
		},

		config(client, config) {
			const room = client.room;
			if (!room || room.owner !== client) return;

			if (room.servermode) {
				room.servermode = false;
			}
			room.config = config;
			util.updateRooms();
		},

		status(client, str) {
			if (typeof str === "string") client.status = str;
			else delete client.status;
			util.updateClients();
		},

		send(client, id, message) {
			const target = clients.get(id);
			if (target && target.owner === client) {
				try {
					target.send(message);
				} catch {
					target.close();
				}
			}
		},

		close(client, id) {
			const target = clients.get(id);
			if (target && target.owner === client) target.close();
		},

		// [M27+] 仅透传扩展清单，不参与任何对局逻辑；上游服务端会忽略未知 type
		extRoster(client, roomKey, roster) {
			if (typeof roomKey !== "string" || !roomKey || !roster || typeof roster !== "object") return;
			let text;
			try {
				text = JSON.stringify(roster);
			} catch {
				return;
			}
			if (text.length > maxRosterBytes) return;
			client.extRoster = roster;
			client.extRoomKey = roomKey;
			const room = rooms.get(roomKey);
			clients.forEach(c => {
				if (c === client) return;
				if ((room && c.room === room) || c.extRoomKey === roomKey) {
					util.sendl(c, "extRoster", client.wsid, roomKey, roster);
				}
			});
		},
	};

	const handleConnection = (ws, req) => {
		const client = ws;
		const ip = req.socket.remoteAddress ?? "";

		// ban check
		if (bannedIps.has(ip)) {
			util.sendl(client, "denied", "banned");
			return setTimeout(() => ws.close(), 500);
		}

		// [M27+] 全局并发与每 IP 连接频率限制
		if (clients.size >= maxClients) {
			util.sendl(client, "denied", "服务器在线已满，请稍后再试");
			return setTimeout(() => ws.close(), 500);
		}
		const now = Date.now();
		const prev = (ipConnects.get(ip) || []).filter(t => now - t < ipWindowMs);
		prev.push(now);
		ipConnects.set(ip, prev);
		const active = (ipActive.get(ip) || 0) + 1;
		ipActive.set(ip, active);
		if (prev.length > maxPerIp || active > maxPerIp) {
			util.sendl(client, "denied", "连接过于频繁，请稍后再试");
			return setTimeout(() => ws.close(), 500);
		}

		client.wsid = util.newId();
		client.clientIp = ip;
		clients.set(client.wsid, client);

		client.keyCheck = setTimeout(() => {
			util.sendl(client, "denied", "key");
			setTimeout(() => client.close(), 500);
		}, 2000);

		util.sendl(client, "roomlist", util.buildRoomList(), util.checkEvents(), util.buildClientList(), client.wsid);

		// heartbeat（上游 60 秒）
		client.heartbeat = setInterval(() => {
			if (client.beat) {
				client.close();
				clearInterval(client.heartbeat);
				return;
			}
			client.beat = true;
			try {
				client.send("heartbeat");
			} catch {
				client.close();
			}
		}, 60000);

		// [M27+] 每连接消息频率限制（心跳豁免）
		let msgTick = Date.now();
		let msgCount = 0;

		client.on("message", msg => {
			const raw = msg.toString();
			if (raw === "heartbeat") {
				client.beat = false;
				return;
			}

			// [M27+] extRoster 为非对局控制消息，先于成员→房主转发处理，使房间成员也能上报清单
			let arr0;
			try {
				arr0 = JSON.parse(raw);
			} catch {}
			if (Array.isArray(arr0) && arr0[0] === "server" && arr0[1] === "extRoster") {
				handlers.extRoster(client, ...arr0.slice(2));
				return;
			}

			// forward from slave to owner（上游）
			if (client.owner) {
				util.sendl(client.owner, "onmessage", client.wsid, raw);
				return;
			}

			// [M27+] 频率限制
			const tickNow = Date.now();
			if (tickNow - msgTick >= 1000) {
				msgTick = tickNow;
				msgCount = 0;
			}
			if (++msgCount > maxMsgPerSec) {
				util.sendl(client, "denied", "操作过于频繁");
				return setTimeout(() => client.close(), 200);
			}

			let arr;
			try {
				arr = JSON.parse(raw);
				if (!Array.isArray(arr)) throw new Error();
			} catch {
				util.sendl(client, "denied", "banned");
				return;
			}

			if (arr.shift() !== "server") return;

			const type = arr.shift();
			const handler = handlers[type];
			if (!handler) return;

			handler(client, ...arr);
		});

		client.on("close", () => {
			clearClientTimers(client);
			const leftActive = Math.max(0, (ipActive.get(ip) || 1) - 1);
			if (leftActive === 0) ipActive.delete(ip);
			else ipActive.set(ip, leftActive);

			rooms.forEach((room, key) => {
				if (room.owner === client) {
					clients.forEach(c => {
						if (c.room === room && c !== client) {
							util.sendl(c, "selfclose");
						}
					});
					rooms.delete(key);
				}
			});

			if (client.owner) util.sendl(client.owner, "onclose", client.wsid);

			clients.delete(client.wsid);

			if (client.room) util.updateRooms();
			else util.updateClients();
		});
	};

	return {
		start() {
			if (httpServer) return Promise.resolve();

			return new Promise((resolve, reject) => {
				httpServer = createHttpServer((req, res) => {
					const path = (req.url || "").split("?")[0];
					if (req.method === "GET" && path === healthPath) {
						res.writeHead(200, {
							"content-type": "application/json; charset=utf-8",
							"cache-control": "no-store",
						});
						res.end(JSON.stringify({
							status: "ok",
							service: "geweisha-noname-online",
							upstream: UPSTREAM,
							protocol: "noname-official-websocket",
							clients: clients.size,
							rooms: rooms.size,
							limits: { maxClients, maxRooms, maxRoomMembers, maxPerIp, maxMsgPerSec },
						}));
						return;
					}
					res.writeHead(404, { "content-type": "text/plain; charset=utf-8" });
					res.end("not found");
				});

				wss = new WebSocketServer({ noServer: true, maxPayload: 1 << 20 });
				wss.on("connection", handleConnection);

				const handleError = (error) => {
					httpServer.off("listening", handleListening);
					httpServer.off("upgrade", handleUpgrade);
					wss = undefined;
					httpServer = undefined;
					reject(error);
				};
				const handleListening = () => {
					httpServer.off("error", handleError);
					resolve();
				};
				const handleUpgrade = (req, socket, head) => {
					wss.handleUpgrade(req, socket, head, ws => wss.emit("connection", ws, req));
				};

				httpServer.once("error", handleError);
				httpServer.once("listening", handleListening);
				httpServer.on("upgrade", handleUpgrade);
				httpServer.listen(port, options.host);
			});
		},

		stop() {
			if (!httpServer) return Promise.resolve();

			const server = httpServer;
			httpServer = undefined;
			const curClients = [...clients];
			for (const [, client] of curClients) {
				clearClientTimers(client);
				client.close();
			}
			return new Promise((resolve, reject) => {
				server.close(error => {
					if (error) reject(error);
					else resolve();
				});
			});
		},

		// [M27+] 仅供本地验收脚本读取限额与状态
		stats() {
			return {
				clients: clients.size,
				rooms: rooms.size,
				upstream: UPSTREAM,
				limits: { maxClients, maxRooms, maxRoomMembers, maxPerIp, maxMsgPerSec },
			};
		},
	};
}

import { createServer } from "./createServer.mjs";

function intEnv(name, fallback, min, max) {
	const raw = process.env[name];
	if (raw === undefined || raw === "") return fallback;
	const n = Number(raw);
	if (!Number.isInteger(n) || n < min || n > max) {
		throw new Error(`Invalid ${name}: ${raw}`);
	}
	return n;
}

const port = intEnv("PORT", 8080, 0, 65535);
const server = createServer({
	port,
	maxClients: intEnv("MAX_CLIENTS", 160, 4, 1000),
	maxRooms: intEnv("MAX_ROOMS", 48, 1, 500),
	maxRoomMembers: intEnv("MAX_ROOM_MEMBERS", 8, 2, 8),
	maxPerIp: intEnv("MAX_PER_IP", 6, 1, 50),
	ipWindowMs: intEnv("IP_WINDOW_MS", 10000, 1000, 600000),
	maxMsgPerSec: intEnv("MAX_MSG_PER_SEC", 120, 10, 1000),
});

const stop = async () => {
	await server.stop();
	process.exit(0);
};
process.on("SIGINT", stop);
process.on("SIGTERM", stop);

await server.start();
console.log(`[M27] noname official-protocol online server listening on ${port}`);
console.log(`[M27] health: http://0.0.0.0:${port}/api/health; limits: ${JSON.stringify(server.stats().limits)}`);

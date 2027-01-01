# M32：CloudBase 云托管（Cloud Run）容器 —— 部署无名杀 v1.11.7 官方 Node 联机服务端
# 构建上下文：仓库根目录（/workspace）；不复制任何官方美术素材，仅服务端协议代码。
FROM node:lts-slim

ENV NODE_ENV=production \
    PORT=8080

WORKDIR /app
COPY deploy/noname-server/package.json ./
RUN npm install --omit=dev --no-audit --no-fund
COPY deploy/noname-server/src ./src

RUN groupadd --system --gid 999 nonroot \
    && useradd --system --gid 999 --uid 999 -m appuser \
    && chown -R appuser:nonroot /app/

USER appuser
EXPOSE 8080
CMD ["node", "src/entry.mjs"]

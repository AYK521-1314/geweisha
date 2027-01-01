FROM node:lts-slim

ENV NODE_ENV=production \
    PORT=8080

WORKDIR /app
COPY package.json ./
RUN npm install --omit=dev --no-audit --no-fund
COPY src ./src

RUN groupadd --system --gid 999 nonroot \
    && useradd --system --gid 999 --uid 999 -m appuser \
    && chown -R appuser:nonroot /app/

USER appuser
EXPOSE 8080
CMD ["node", "src/entry.mjs"]

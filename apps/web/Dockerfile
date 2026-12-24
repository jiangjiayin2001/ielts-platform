FROM node:24.19.0-bookworm-slim@sha256:a9f5f7c91a432850b2a8a7797adf5eadb6c733ceed61167806cee7ea7fbc29df AS build

ENV CI=true
ENV COREPACK_ENABLE_DOWNLOAD_PROMPT=0

WORKDIR /workspace

COPY package.json pnpm-lock.yaml pnpm-workspace.yaml ./
COPY apps/web/package.json apps/web/package.json

RUN corepack enable \
    && corepack prepare pnpm@11.25.0 --activate \
    && pnpm install --frozen-lockfile

COPY apps/web ./apps/web

RUN pnpm --filter @ielts/web build

FROM nginx:1.29.8-alpine@sha256:5616878291a2eed594aee8db4dade5878cf7edcb475e59193904b198d9b830de AS runtime

COPY apps/web/nginx.conf /etc/nginx/nginx.conf
COPY --from=build /workspace/apps/web/dist /usr/share/nginx/html

# 接口文档页直接渲染仓库契约，保证文档与实现同源（契约在 CI 单独校验）。
COPY contracts/openapi/platform.yaml /usr/share/nginx/html/openapi/platform.yaml

RUN mkdir -p /tmp/client_temp /tmp/proxy_temp /tmp/fastcgi_temp /tmp/uwsgi_temp /tmp/scgi_temp \
    && chown -R nginx:nginx /usr/share/nginx/html /tmp/client_temp /tmp/proxy_temp /tmp/fastcgi_temp /tmp/uwsgi_temp /tmp/scgi_temp

ARG VERSION=m0-9
LABEL org.opencontainers.image.version=$VERSION
USER nginx
EXPOSE 8080

CMD ["nginx", "-g", "daemon off;"]
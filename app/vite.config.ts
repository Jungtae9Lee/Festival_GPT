/// <reference types="vitest/config" />
import { defineConfig, loadEnv, type Plugin } from 'vite';
import react from '@vitejs/plugin-react';
import { VitePWA } from 'vite-plugin-pwa';
import basicSsl from '@vitejs/plugin-basic-ssl';
import type { IncomingMessage } from 'node:http';
import { routes } from './server/handlers.ts';

// 개발 서버에서 /api/* 를 server/handlers.ts 로 연결한다 (배포 시에는 Vercel 함수 api/*.ts 가 같은 일을 한다).
function apiDevServer(): Plugin {
  return {
    name: 'api-dev-server',
    configureServer(server) {
      server.middlewares.use(async (req: IncomingMessage, res, next) => {
        const path = (req.url ?? '').split('?')[0];
        const handler = routes[path];
        if (!handler) return next();
        try {
          const chunks: Buffer[] = [];
          for await (const c of req) chunks.push(c as Buffer);
          const body = chunks.length ? Buffer.concat(chunks) : undefined;
          const headers = new Headers();
          for (const [k, v] of Object.entries(req.headers)) if (typeof v === 'string' && !k.startsWith(':')) headers.set(k, v); // HTTP/2 가짜 헤더(:method 등)는 뺀다
          const request = new Request(`http://localhost${req.url}`, {
            method: req.method,
            headers,
            body: req.method === 'GET' || req.method === 'HEAD' ? undefined : body,
          });
          const response = await handler(request);
          res.statusCode = response.status;
          response.headers.forEach((v, k) => res.setHeader(k, v));
          res.end(Buffer.from(await response.arrayBuffer()));
        } catch (e) {
          res.statusCode = 500;
          res.end(JSON.stringify({ error: String(e) }));
        }
      });
    },
  };
}

export default defineConfig(({ mode }) => {
  // .env.local 의 OPENAI_* 를 서버 쪽 process.env 로만 올린다 (VITE_ 접두사가 없으므로 번들에 들어가지 않는다).
  const env = loadEnv(mode, process.cwd(), 'OPENAI_');
  for (const [k, v] of Object.entries(env)) process.env[k] ??= v;

  // npm run dev:https 는 --mode https 로 켠다 (윈도우 cmd/PowerShell 에서도 되도록 환경변수 대신 모드를 쓴다).
  const https = mode === 'https' || Boolean(process.env.HTTPS_DEV);
  // npm run build:pages: GitHub Pages(https://<계정>.github.io/<저장소>/)용 정적 빌드. 서버 함수가 없어 항상 목업 모드.
  const pages = mode === 'pages';
  const base = pages ? (process.env.PAGES_BASE ?? '/Festival_GPT/') : '/';

  return {
    base,
    plugins: [
      react(),
      // 휴대폰에서 같은 와이파이로 열 때 마이크·서비스워커는 HTTPS에서만 동작한다 → npm run dev:https
      ...(https ? [basicSsl()] : []),
      apiDevServer(),
      VitePWA({
        registerType: 'autoUpdate',
        includeAssets: ['icon.svg', 'apple-touch-icon.png'],
        manifest: {
          name: '말한장 · 말로 남기는 사진 일기',
          short_name: '말한장',
          description: '말 한마디와 사진 몇 장으로 오늘의 한 장을 남겨요.',
          lang: 'ko',
          start_url: base,
          scope: base,
          display: 'standalone',
          orientation: 'portrait',
          background_color: '#F6F3EC',
          theme_color: '#F6F3EC',
          icons: [
            { src: 'icon-192.png', sizes: '192x192', type: 'image/png' },
            { src: 'icon-512.png', sizes: '512x512', type: 'image/png' },
            { src: 'icon-512.png', sizes: '512x512', type: 'image/png', purpose: 'maskable' },
          ],
        },
        workbox: {
          // 한글 웹폰트는 유니코드 구간별로 수백 개로 쪼개져 있어 미리 받지 않고, 쓸 때 받아 캐시한다.
          globPatterns: ['**/*.{js,css,html,svg,png}'],
          navigateFallbackDenylist: [/^\/api\//],
          runtimeCaching: [
            {
              urlPattern: ({ request }) => request.destination === 'font',
              handler: 'CacheFirst',
              options: { cacheName: 'fonts', expiration: { maxEntries: 400, maxAgeSeconds: 60 * 60 * 24 * 365 } },
            },
          ],
        },
      }),
    ],
    test: {
      environment: 'node',
      include: ['tests/**/*.test.ts'],
    },
  };
});

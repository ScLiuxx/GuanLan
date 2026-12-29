import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));

const candidates = [
  process.env.DIST_DIR,
  path.join(__dirname, 'build/dist/wasmJs/productionExecutable'),
  path.join(__dirname, 'build/dist/wasmJs/developmentExecutable'),
  path.join(__dirname, 'build/kotlin-webpack/wasmJs/productionExecutable'),
  path.join(__dirname, 'build/kotlin-webpack/wasmJs/developmentExecutable'),
].filter(Boolean);

const resolveRoot = () => candidates.find((dir) => fs.existsSync(path.join(dir, 'index.html')));
if (!resolveRoot()) {
  console.error('[MingLan] 未找到构建产物，请先执行 npm run build（对应 Gradle 任务 wasmJsBrowserDevelopmentExecutableDistribution）。');
  process.exit(1);
}

const mimeTypes = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8',
  '.wasm': 'application/wasm',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.woff': 'font/woff',
  '.woff2': 'font/woff2',
  '.ttf': 'font/ttf',
  '.otf': 'font/otf',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.svg': 'image/svg+xml',
  '.ico': 'image/x-icon',
  '.webp': 'image/webp',
  '.txt': 'text/plain; charset=utf-8',
  '.csv': 'text/csv; charset=utf-8',
};

function createServer(port) {
  const server = http.createServer((req, res) => {
    try {
      const root = resolveRoot();
      if (!root) {
        res.writeHead(503, { 'Content-Type': 'text/plain; charset=utf-8' });
        res.end('Build output not found. Run npm run build first.');
        return;
      }
      const urlObj = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);
      let pathname = decodeURIComponent(urlObj.pathname);
      if (pathname === '/') pathname = '/index.html';

      const safePath = path.normalize(pathname).replace(/^(\.\.[/\\])+/, '');
      let filePath = path.join(root, safePath);
      if (!filePath.startsWith(root)) {
        res.writeHead(403);
        res.end('Forbidden');
        return;
      }

      if (!fs.existsSync(filePath) || fs.statSync(filePath).isDirectory()) {
        const ext = path.extname(pathname);
        if (ext && ext !== '.html') {
          res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
          res.end('Not Found');
          return;
        }
        filePath = path.join(root, 'index.html');
      }

      const ext = path.extname(filePath).toLowerCase();
      const type = mimeTypes[ext] || 'application/octet-stream';
      const stat = fs.statSync(filePath);
      const noCache = ext === '.html' || ext === '.js' || ext === '.mjs' || ext === '.wasm';
      res.writeHead(200, {
        'Content-Type': type,
        'Content-Length': stat.size,
        'Cache-Control': noCache ? 'no-cache, no-store, must-revalidate' : 'public, max-age=86400',
        'Access-Control-Allow-Origin': '*',
      });
      if (req.method === 'HEAD') {
        res.end();
      } else {
        fs.createReadStream(filePath).pipe(res);
      }
    } catch (err) {
      res.writeHead(500, { 'Content-Type': 'text/plain; charset=utf-8' });
      res.end('Internal Server Error: ' + err.message);
    }
  });

  server.on('error', (err) => {
    console.warn(`[MingLan] 端口 ${port} 暂不可用（${err.code || err.message}），已跳过`);
  });
  server.listen(port, '0.0.0.0', () => {
    console.log(`[MingLan] 明澜智投 Pro 已启动: http://localhost:${port}  (静态目录: ${path.relative(__dirname, resolveRoot())})`);
  });
}

const primaryPort = Number(process.env.PORT || 3000);
const ports = Array.from(new Set([primaryPort, 16000, 8080].filter((p) => Number.isFinite(p) && p > 0)));
ports.forEach(createServer);

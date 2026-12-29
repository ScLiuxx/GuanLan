const fs = require("node:fs");
const path = require("node:path");

const loaderDir = path.resolve(__dirname, "loaders");
const loaderPath = path.join(loaderDir, "skiko-no-tail-call.cjs");
fs.mkdirSync(loaderDir, { recursive: true });
fs.writeFileSync(
  loaderPath,
  'const lazyExport = /^(export let ([\\w$]+) = )\\(\\.\\.\\.a\\) => (\\(\\2 = loadedWasm\\._\\["\\2"\\]\\)\\(\\.\\.\\.a\\))/gm;\n' +
  'module.exports = function (source) {\n' +
  '  const patched = source.replace(lazyExport, (_, declaration, name, call) => `${declaration}(...a) => { try { return ${call}; } catch (error) { throw error; } }`);\n' +
  '  return patched;\n' +
  '};\n',
  "utf8",
);

config.module.rules.push({
  test: /[\\/]skiko\.mjs$/,
  loader: loaderPath,
});

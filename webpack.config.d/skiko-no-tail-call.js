config.module.rules.push({
  test: /[\\/]skiko\.mjs$/,
  loader: require("node:path").resolve(__dirname, "loaders/skiko-no-tail-call.cjs"),
});

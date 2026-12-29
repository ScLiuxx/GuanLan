const lazyExport = /^(export let ([\w$]+) = )\(\.\.\.a\) => (\(\2 = loadedWasm\._\["\2"\]\)\(\.\.\.a\))/gm;

module.exports = function (source) {
  const patched = source.replace(lazyExport, (_, declaration, name, call) => (
    `${declaration}(...a) => { try { return ${call}; } catch (error) { throw error; } }`
  ));
  if (patched === source) {
    throw new Error("Skiko export format changed. Review the WebKit #329421 workaround.");
  }
  return patched;
};

# Genera Bolsillo-iPhone.js: la plantilla de Scriptable con app.html dentro (como texto JS seguro).
import json, pathlib
root = pathlib.Path(__file__).resolve().parent
html = (root.parent / "app/src/main/assets/app.html").read_text(encoding="utf-8")
tpl = (root / "bolsillo.template.js").read_text(encoding="utf-8")
ver = json.loads((root / "version.json").read_text(encoding="utf-8"))["version"]
assert tpl.count("__HTML__") == 1 and tpl.count("__VERSION__") == 1
out = tpl.replace("__VERSION__", str(int(ver))).replace("__HTML__", json.dumps(html, ensure_ascii=True))
(root.parent / "Bolsillo-iPhone.js").write_text(out, encoding="utf-8")
print("LISTO: Bolsillo-iPhone.js v" + str(ver), len(out.encode("utf-8")) // 1024, "KB")
